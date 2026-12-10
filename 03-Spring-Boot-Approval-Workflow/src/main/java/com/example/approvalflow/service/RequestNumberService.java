package com.example.approvalflow.service;

import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.repository.RequestRepository;
import org.springframework.stereotype.Service;

import java.time.Year;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RequestNumberService {

    private final RequestRepository requestRepository;
    private final AtomicInteger sequence = new AtomicInteger(0);
    private volatile boolean initialized = false;

    public RequestNumberService(RequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    /**
     * Generates a concurrency-safe unique request number (REQ-YYYY-XXXXXX)
     * without introducing a third MongoDB counter collection.
     */
    public synchronized String next() {
        int year = Year.now().getValue();
        if (!initialized) {
            seedFromExisting();
            initialized = true;
        }

        String candidate;
        do {
            int nextNum = sequence.incrementAndGet();
            candidate = String.format("REQ-%d-%06d", year, nextNum);
        } while (requestRepository.existsByRequestNo(candidate));

        return candidate;
    }

    private void seedFromExisting() {
        requestRepository.findTopByOrderByRequestNoDesc()
                .map(ApprovalRequest::getRequestNo)
                .ifPresent(latest -> {
                    int lastDash = latest.lastIndexOf('-');
                    if (lastDash >= 0 && lastDash + 1 < latest.length()) {
                        try {
                            int parsed = Integer.parseInt(latest.substring(lastDash + 1));
                            if (parsed > sequence.get()) {
                                sequence.set(parsed);
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    }
                });
    }
}
