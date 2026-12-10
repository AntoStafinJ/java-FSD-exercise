package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
public class RequestService {

    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final RequestNumberService requestNumberService;

    public RequestService(RequestRepository requestRepository,
                          UserRepository userRepository,
                          UserService userService,
                          RequestNumberService requestNumberService) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.requestNumberService = requestNumberService;
    }

    public RequestResponseDto create(CreateRequestDto dto) {
        User creator = userService.findActiveUserOrThrow(dto.createdByUserId(), "Creator");
        Instant now = Instant.now();

        ApprovalRequest request = new ApprovalRequest();
        request.setRequestNo(requestNumberService.next());
        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));
        request.setArchived(false);
        request.setDeleted(false);
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "CREATED",
                null,
                RequestStatus.DRAFT,
                toActor(creator),
                "Draft request created",
                now
        ));

        creator.setActiveRequestCount(creator.getActiveRequestCount() + 1);
        creator.setUpdatedAt(now);
        userRepository.save(creator);

        return toDto(requestRepository.save(request));
    }

    public List<RequestResponseDto> getAll(RequestStatus status,
                                           RequestCategory category,
                                           RequestPriority priority,
                                           Boolean archived,
                                           int page,
                                           int size) {
        if (page < 0 || size <= 0) {
            throw new BadRequestException("Invalid pagination parameters: page must be >= 0 and size > 0");
        }

        List<ApprovalRequest> filtered = requestRepository.findByDeletedFalse().stream()
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> category == null || r.getCategory() == category)
                .filter(r -> priority == null || r.getPriority() == priority)
                .filter(r -> archived == null || r.isArchived() == archived)
                .sorted(Comparator.comparing(
                        ApprovalRequest::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        int fromIndex = Math.min(page * size, filtered.size());
        int toIndex = Math.min(fromIndex + size, filtered.size());
        return filtered.subList(fromIndex, toIndex).stream()
                .map(this::toDto)
                .toList();
    }

    public RequestResponseDto getById(String id) {
        return toDto(findActiveRequestOrThrow(id));
    }

    public List<RequestResponseDto> getByUser(String userId) {
        userService.findUserOrThrow(userId);
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId).stream()
                .map(this::toDto)
                .toList();
    }

    public RequestResponseDto submit(String id, SubmitRequestDto dto) {
        ApprovalRequest request = findActiveRequestOrThrow(id);
        if (request.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be submitted");
        }

        User reviewer = findReviewerOrThrow(dto.reviewerUserId());
        Instant now = Instant.now();

        request.setStatus(RequestStatus.PENDING);
        request.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        request.setSubmittedAt(now);
        request.setSla(new ApprovalRequest.SlaInfo(calculateDueAt(request.getPriority(), now), false, null));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "SUBMITTED",
                RequestStatus.DRAFT,
                RequestStatus.PENDING,
                toActor(reviewer),
                "Submitted for approval review",
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto approve(String id, RequestDecisionDto dto) {
        return decide(id, dto, true);
    }

    public RequestResponseDto reject(String id, RequestDecisionDto dto) {
        return decide(id, dto, false);
    }

    public RequestResponseDto escalate(String id) {
        ApprovalRequest request = findActiveRequestOrThrow(id);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING requests can be escalated");
        }

        Instant now = Instant.now();
        Instant dueAt = request.getSla() != null ? request.getSla().getDueAt() : now;
        request.setStatus(RequestStatus.ESCALATED);
        request.setEscalatedAt(now);
        request.setSla(new ApprovalRequest.SlaInfo(dueAt, true, now));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "ESCALATED",
                RequestStatus.PENDING,
                RequestStatus.ESCALATED,
                null,
                "Request escalated due to SLA breach",
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto close(String id) {
        ApprovalRequest request = findActiveRequestOrThrow(id);
        RequestStatus previous = request.getStatus();
        if (previous != RequestStatus.APPROVED && previous != RequestStatus.REJECTED) {
            throw new BadRequestException("Only APPROVED or REJECTED requests can be closed");
        }

        Instant now = Instant.now();
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "CLOSED",
                previous,
                RequestStatus.CLOSED,
                null,
                "Request closed",
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto archive(String id) {
        ApprovalRequest request = findActiveRequestOrThrow(id);
        if (request.isArchived()) {
            throw new BadRequestException("Request is already archived");
        }

        Instant now = Instant.now();
        request.setArchived(true);
        request.setArchivedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "ARCHIVED",
                request.getStatus(),
                request.getStatus(),
                null,
                "Request archived",
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public void softDelete(String id) {
        ApprovalRequest request = findActiveRequestOrThrow(id);
        Instant now = Instant.now();

        request.setDeleted(true);
        request.setDeletedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                "DELETED",
                request.getStatus(),
                request.getStatus(),
                null,
                "Request soft-deleted",
                now
        ));

        if (isOpenWorkflowState(request.getStatus())) {
            decrementCreatorActiveCount(request, now);
        }

        requestRepository.save(request);
    }

    private RequestResponseDto decide(String id, RequestDecisionDto dto, boolean approved) {
        ApprovalRequest request = findActiveRequestOrThrow(id);
        RequestStatus previous = request.getStatus();
        if (previous != RequestStatus.PENDING && previous != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }

        User reviewer = findReviewerOrThrow(dto.reviewerUserId());
        String reason = dto.reason() != null ? dto.reason().trim() : "";
        if (!approved && reason.isEmpty()) {
            throw new BadRequestException("Reason is required when rejecting a request");
        }

        Instant now = Instant.now();
        RequestStatus targetStatus = approved ? RequestStatus.APPROVED : RequestStatus.REJECTED;
        String outcome = targetStatus.name();
        ApprovalRequest.DecisionActor actor = toActor(reviewer);

        request.setStatus(targetStatus);
        request.setDecision(new ApprovalRequest.Decision(
                outcome,
                actor,
                reason.isEmpty() ? "Approved by reviewer" : reason,
                now
        ));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new ApprovalRequest.HistoryEntry(
                outcome,
                previous,
                targetStatus,
                actor,
                reason.isEmpty() ? outcome : reason,
                now
        ));

        decrementCreatorActiveCount(request, now);
        return toDto(requestRepository.save(request));
    }

    private ApprovalRequest findActiveRequestOrThrow(String id) {
        return requestRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found with id: " + id));
    }

    private User findReviewerOrThrow(String reviewerUserId) {
        User reviewer = userService.findActiveUserOrThrow(reviewerUserId, "Reviewer");
        if (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN) {
            throw new BadRequestException("User does not have REVIEWER or ADMIN role");
        }
        return reviewer;
    }

    private void decrementCreatorActiveCount(ApprovalRequest request, Instant now) {
        if (request.getCreatedBy() == null || request.getCreatedBy().getUserId() == null) {
            return;
        }
        userRepository.findById(request.getCreatedBy().getUserId()).ifPresent(creator -> {
            creator.setActiveRequestCount(Math.max(0, creator.getActiveRequestCount() - 1));
            creator.setUpdatedAt(now);
            userRepository.save(creator);
        });
    }

    private boolean isOpenWorkflowState(RequestStatus status) {
        return status == RequestStatus.DRAFT
                || status == RequestStatus.PENDING
                || status == RequestStatus.ESCALATED;
    }

    private Instant calculateDueAt(RequestPriority priority, Instant submittedAt) {
        return switch (priority) {
            case CRITICAL -> submittedAt.plus(Duration.ofHours(4));
            case HIGH -> submittedAt.plus(Duration.ofHours(24));
            case MEDIUM -> submittedAt.plus(Duration.ofHours(48));
            case LOW -> submittedAt.plus(Duration.ofHours(72));
        };
    }

    private ApprovalRequest.DecisionActor toActor(User user) {
        return new ApprovalRequest.DecisionActor(
                user.getId(),
                user.getName(),
                user.getRole().name()
        );
    }

    public RequestResponseDto toDto(ApprovalRequest r) {
        return new RequestResponseDto(
                r.getId(),
                r.getRequestNo(),
                r.getTitle(),
                r.getDescription(),
                r.getCategory(),
                r.getPriority(),
                r.getStatus(),
                r.getCreatedBy(),
                r.getAssignedReviewer(),
                r.getSubmittedAt(),
                r.getSla(),
                r.getEscalatedAt(),
                r.getDecision(),
                r.getClosedAt(),
                r.isArchived(),
                r.getArchivedAt(),
                r.getHistory(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                r.getVersion()
        );
    }
}
