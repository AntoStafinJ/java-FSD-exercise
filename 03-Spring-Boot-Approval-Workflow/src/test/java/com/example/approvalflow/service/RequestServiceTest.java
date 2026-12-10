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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock
    private RequestRepository requestRepository;

    @Mock
    private UserRepository userRepository;

    private RequestService requestService;

    private User activeUser;
    private User inactiveUser;
    private User reviewer;

    @BeforeEach
    void setUp() {
        UserService userService = new UserService(userRepository, new BCryptPasswordEncoder());
        RequestNumberService numberService = new RequestNumberService(requestRepository);
        requestService = new RequestService(requestRepository, userRepository, userService, numberService);

        activeUser = new User("Asha Nair", "asha@example.com", "hash", Role.USER, true, 0,
                null, Instant.now(), Instant.now(), 1);
        activeUser.setId("6744b0a1f1a2b3c4d5e6f004");

        inactiveUser = new User("Sneha Patel", "sneha@example.com", "hash", Role.USER, false, 0,
                null, Instant.now(), Instant.now(), 1);
        inactiveUser.setId("6744b0a1f1a2b3c4d5e6f006");

        reviewer = new User("Ravi Kumar", "ravi@example.com", "hash", Role.REVIEWER, true, 0,
                null, Instant.now(), Instant.now(), 1);
        reviewer.setId("6744b0a1f1a2b3c4d5e6f002");
    }

    @Test
    void fullWorkflowCreateSubmitApproveCloseAndSoftDelete() {
        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f004")).thenReturn(Optional.of(activeUser));
        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f002")).thenReturn(Optional.of(reviewer));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.findTopByOrderByRequestNoDesc()).thenReturn(Optional.empty());
        when(requestRepository.existsByRequestNo(any())).thenReturn(false);

        ApprovalRequest[] store = new ApprovalRequest[1];
        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId("6744c0a1f1a2b3c4d5e6f703");
            }
            store[0] = r;
            return r;
        });
        when(requestRepository.findByIdAndDeletedFalse("6744c0a1f1a2b3c4d5e6f703"))
                .thenAnswer(inv -> store[0] != null && !store[0].isDeleted() ? Optional.of(store[0]) : Optional.empty());

        RequestResponseDto created = requestService.create(new CreateRequestDto(
                "New monitor", "27-inch workstation monitor",
                RequestCategory.IT, RequestPriority.MEDIUM, "6744b0a1f1a2b3c4d5e6f004"));

        assertEquals(RequestStatus.DRAFT, created.status());
        assertEquals(1, activeUser.getActiveRequestCount());
        assertEquals(1, created.history().size());

        RequestResponseDto submitted = requestService.submit(created.id(), new SubmitRequestDto("6744b0a1f1a2b3c4d5e6f002"));
        assertEquals(RequestStatus.PENDING, submitted.status());
        assertNotNull(submitted.sla());
        assertEquals("Ravi Kumar", submitted.assignedReviewer().getName());

        RequestResponseDto approved = requestService.approve(created.id(),
                new RequestDecisionDto("6744b0a1f1a2b3c4d5e6f002", "Approved for team"));
        assertEquals(RequestStatus.APPROVED, approved.status());
        assertEquals(0, activeUser.getActiveRequestCount());
        assertEquals("APPROVED", approved.decision().getOutcome());

        RequestResponseDto closed = requestService.close(created.id());
        assertEquals(RequestStatus.CLOSED, closed.status());

        requestService.softDelete(created.id());
        assertTrue(store[0].isDeleted());
        assertThrows(ResourceNotFoundException.class, () -> requestService.getById(created.id()));
    }

    @Test
    void negativeWorkflowValidationsEnforced() {
        when(userRepository.findById("unknown")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () ->
                requestService.create(new CreateRequestDto("Title", "Desc", RequestCategory.IT, RequestPriority.LOW, "unknown")));

        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f006")).thenReturn(Optional.of(inactiveUser));
        assertThrows(BadRequestException.class, () ->
                requestService.create(new CreateRequestDto("Title", "Desc", RequestCategory.IT, RequestPriority.LOW, "6744b0a1f1a2b3c4d5e6f006")));

        ApprovalRequest pending = new ApprovalRequest();
        pending.setId("req-1");
        pending.setStatus(RequestStatus.PENDING);
        when(requestRepository.findByIdAndDeletedFalse("req-1")).thenReturn(Optional.of(pending));
        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f004")).thenReturn(Optional.of(activeUser));

        // USER role cannot approve
        assertThrows(BadRequestException.class, () ->
                requestService.approve("req-1", new RequestDecisionDto("6744b0a1f1a2b3c4d5e6f004", "Trying to self-approve")));

        // Rejecting requires non-blank reason
        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f002")).thenReturn(Optional.of(reviewer));
        assertThrows(BadRequestException.class, () ->
                requestService.reject("req-1", new RequestDecisionDto("6744b0a1f1a2b3c4d5e6f002", " ")));

        // Cannot approve a DRAFT request
        pending.setStatus(RequestStatus.DRAFT);
        assertThrows(BadRequestException.class, () ->
                requestService.approve("req-1", new RequestDecisionDto("6744b0a1f1a2b3c4d5e6f002", "Too early")));
    }

    @Test
    void escalateAndFiltersWork() {
        ApprovalRequest req = new ApprovalRequest();
        req.setId("req-5");
        req.setRequestNo("REQ-2026-000005");
        req.setCategory(RequestCategory.IT);
        req.setPriority(RequestPriority.CRITICAL);
        req.setStatus(RequestStatus.PENDING);
        req.setCreatedAt(Instant.now());

        when(requestRepository.findByIdAndDeletedFalse("req-5")).thenReturn(Optional.of(req));
        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.findByDeletedFalse()).thenReturn(List.of(req));

        RequestResponseDto escalated = requestService.escalate("req-5");
        assertEquals(RequestStatus.ESCALATED, escalated.status());
        assertTrue(escalated.sla().isBreached());

        List<RequestResponseDto> list = requestService.getAll(RequestStatus.ESCALATED, RequestCategory.IT, null, false, 0, 10);
        assertEquals(1, list.size());
    }
}
