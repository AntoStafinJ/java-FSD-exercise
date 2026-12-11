package com.example.approval.service;

import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.request.CreateRequestDto;
import com.example.approval.dto.request.RequestDecisionDto;
import com.example.approval.dto.request.RequestResponseDto;
import com.example.approval.dto.request.RequestSearchDto;
import com.example.approval.dto.request.UpdateRequestDto;
import com.example.approval.exception.BadRequestException;
import com.example.approval.exception.ForbiddenException;
import com.example.approval.exception.ResourceNotFoundException;
import com.example.approval.mapper.DtoMapper;
import com.example.approval.model.ApprovalRequest;
import com.example.approval.model.User;
import com.example.approval.model.enums.ActorRole;
import com.example.approval.model.enums.DecisionOutcome;
import com.example.approval.model.enums.HistoryAction;
import com.example.approval.model.enums.RequestStatus;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.RequestRepository;
import com.example.approval.repository.UserRepository;
import com.example.approval.security.UserPrincipal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class RequestService {

    private static final Duration SLA_DURATION = Duration.ofDays(3);

    private final RequestRepository requests;
    private final UserRepository users;
    private final RequestNumberService numberService;

    public RequestService(RequestRepository requests, UserRepository users, RequestNumberService numberService) {
        this.requests = requests;
        this.users = users;
        this.numberService = numberService;
    }

    public RequestResponseDto create(UserPrincipal principal, CreateRequestDto dto) {
        User actor = principal.getUser();
        Instant now = Instant.now();

        ApprovalRequest req = new ApprovalRequest();
        req.setRequestNo(numberService.next());
        req.setTitle(dto.title().trim());
        req.setDescription(dto.description().trim());
        req.setCategory(dto.category());
        req.setPriority(dto.priority());
        req.setStatus(RequestStatus.DRAFT);
        req.setCreatedBy(new ApprovalRequest.UserSnapshot(actor.getId(), actor.getName(), ActorRole.from(actor.getRole())));
        req.setArchived(Boolean.FALSE);
        req.setDeleted(Boolean.FALSE);
        req.setCreatedAt(now);
        req.setUpdatedAt(now);
        req.setVersion(0L);
        req.setHistory(new ArrayList<>(List.of(
                new ApprovalRequest.HistoryEntry(
                        HistoryAction.CREATED, null, RequestStatus.DRAFT, actorOf(actor), "Request created", now))));

        return DtoMapper.request(requests.save(req));
    }

    public PageResponseDto<RequestResponseDto> list(UserPrincipal principal, RequestSearchDto search) {
        User actor = principal.getUser();
        List<ApprovalRequest> base = requests.findByDeletedFalseOrderByCreatedAtDesc();
        if (actor.getRole() == Role.USER) {
            base = base.stream().filter(r -> isCreator(actor, r)).toList();
        }

        List<ApprovalRequest> filtered = base.stream()
                .filter(r -> search.status() == null || r.getStatus() == search.status())
                .filter(r -> search.priority() == null || r.getPriority() == search.priority())
                .filter(r -> search.category() == null || r.getCategory() == search.category())
                .filter(r -> search.createdByUserId() == null || search.createdByUserId().isBlank()
                        || (r.getCreatedBy() != null && search.createdByUserId().equals(r.getCreatedBy().getUserId())))
                .filter(r -> search.assignedReviewerId() == null || search.assignedReviewerId().isBlank()
                        || (r.getAssignedReviewer() != null && search.assignedReviewerId().equals(r.getAssignedReviewer().getUserId())))
                .toList();

        int page = search.page() == null ? 0 : Math.max(0, search.page());
        int size = search.size() == null ? 20 : Math.min(100, Math.max(1, search.size()));
        return paginate(filtered, page, size);
    }

    public PageResponseDto<RequestResponseDto> listByUser(UserPrincipal principal, String targetUserId, int page, int size) {
        User actor = principal.getUser();
        if (actor.getRole() == Role.USER && !Objects.equals(actor.getId(), targetUserId)) {
            throw new ForbiddenException("Users may only view their own requests");
        }
        List<ApprovalRequest> list = requests.findByDeletedFalseOrderByCreatedAtDesc().stream()
                .filter(r -> r.getCreatedBy() != null && Objects.equals(r.getCreatedBy().getUserId(), targetUserId))
                .toList();
        return paginate(list, Math.max(0, page), Math.min(100, Math.max(1, size)));
    }

    public RequestResponseDto get(UserPrincipal principal, String id) {
        User actor = principal.getUser();
        ApprovalRequest req = findActiveRequest(id);
        if (actor.getRole() == Role.USER && !isCreator(actor, req)) {
            throw new ForbiddenException("You do not have access to this request");
        }
        return DtoMapper.request(req);
    }

    public RequestResponseDto update(UserPrincipal principal, String id, UpdateRequestDto dto) {
        User actor = principal.getUser();
        ApprovalRequest req = findActiveRequest(id);
        if (!isCreator(actor, req)) {
            throw new ForbiddenException("Only the creator can update this request");
        }
        if (req.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be updated");
        }
        Instant now = Instant.now();
        req.setTitle(dto.title().trim());
        req.setDescription(dto.description().trim());
        req.setCategory(dto.category());
        req.setPriority(dto.priority());
        req.setUpdatedAt(now);
        req.setVersion((req.getVersion() == null ? 0L : req.getVersion()) + 1L);
        return DtoMapper.request(requests.save(req));
    }

    public RequestResponseDto submit(UserPrincipal principal, String id) {
        User actor = principal.getUser();
        ApprovalRequest req = findActiveRequest(id);
        if (!isCreator(actor, req)) {
            throw new ForbiddenException("Only the creator can submit this request");
        }
        if (req.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be submitted");
        }
        Instant now = Instant.now();
        req.setStatus(RequestStatus.PENDING);
        req.setSubmittedAt(now);
        req.setSla(new ApprovalRequest.SlaInfo(now.plus(SLA_DURATION), Boolean.FALSE, null));
        appendHistory(req, HistoryAction.SUBMITTED, RequestStatus.DRAFT, RequestStatus.PENDING, actor,
                "Submitted for approval", now);
        return DtoMapper.request(requests.save(req));
    }

    public RequestResponseDto assign(UserPrincipal principal, String id, String reviewerId) {
        User actor = principal.getUser();
        if (actor.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only ADMIN can assign reviewers");
        }
        ApprovalRequest req = findActiveRequest(id);
        User reviewer = users.findById(reviewerId)
                .orElseThrow(() -> new ResourceNotFoundException("Reviewer not found"));
        if (reviewer.getRole() != Role.REVIEWER || !Boolean.TRUE.equals(reviewer.getActive())) {
            throw new BadRequestException("Assigned user must be an active REVIEWER");
        }
        Instant now = Instant.now();
        req.setAssignedReviewer(new ApprovalRequest.UserSnapshot(
                reviewer.getId(), reviewer.getName(), ActorRole.from(reviewer.getRole())));
        appendHistory(req, HistoryAction.ASSIGNED, req.getStatus(), req.getStatus(), actor,
                "Assigned to " + reviewer.getName(), now);
        return DtoMapper.request(requests.save(req));
    }

    public RequestResponseDto approve(UserPrincipal principal, String id, RequestDecisionDto dto) {
        return decide(principal, id, dto, RequestStatus.APPROVED, DecisionOutcome.APPROVED, HistoryAction.APPROVED);
    }

    public RequestResponseDto reject(UserPrincipal principal, String id, RequestDecisionDto dto) {
        return decide(principal, id, dto, RequestStatus.REJECTED, DecisionOutcome.REJECTED, HistoryAction.REJECTED);
    }

    private RequestResponseDto decide(UserPrincipal principal, String id, RequestDecisionDto dto,
                                      RequestStatus targetStatus, DecisionOutcome outcome, HistoryAction action) {
        User actor = principal.getUser();
        if (actor.getRole() != Role.REVIEWER && actor.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only REVIEWER or ADMIN can decide requests");
        }
        ApprovalRequest req = findActiveRequest(id);
        if (actor.getRole() == Role.REVIEWER && req.getAssignedReviewer() != null
                && !Objects.equals(req.getAssignedReviewer().getUserId(), actor.getId())) {
            throw new ForbiddenException("Request is assigned to a different reviewer");
        }
        if (req.getStatus() != RequestStatus.PENDING && req.getStatus() != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }
        Instant now = Instant.now();
        RequestStatus from = req.getStatus();
        String reason = dto != null && dto.reason() != null ? dto.reason().trim() : null;
        req.setStatus(targetStatus);
        req.setDecision(new ApprovalRequest.Decision(outcome, actorOf(actor), reason, now));
        appendHistory(req, action, from, targetStatus, actor, reason != null ? reason : action.name(), now);
        return DtoMapper.request(requests.save(req));
    }

    public RequestResponseDto escalate(UserPrincipal principal, String id) {
        User actor = principal.getUser();
        if (actor.getRole() != Role.REVIEWER && actor.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only REVIEWER or ADMIN can escalate requests");
        }
        ApprovalRequest req = findActiveRequest(id);
        if (req.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING requests can be escalated");
        }
        Instant now = Instant.now();
        if (req.getSla() == null || req.getSla().getDueAt() == null || now.isBefore(req.getSla().getDueAt())) {
            throw new BadRequestException("SLA deadline has not passed");
        }
        req.setStatus(RequestStatus.ESCALATED);
        req.setEscalatedAt(now);
        req.getSla().setBreached(Boolean.TRUE);
        req.getSla().setBreachedAt(now);
        appendHistory(req, HistoryAction.ESCALATED, RequestStatus.PENDING, RequestStatus.ESCALATED, actor,
                "SLA breached", now);
        return DtoMapper.request(requests.save(req));
    }

    public RequestResponseDto close(UserPrincipal principal, String id) {
        User actor = principal.getUser();
        if (actor.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only ADMIN can close requests");
        }
        ApprovalRequest req = findActiveRequest(id);
        if (req.getStatus() != RequestStatus.APPROVED && req.getStatus() != RequestStatus.REJECTED) {
            throw new BadRequestException("Only APPROVED or REJECTED requests can be closed");
        }
        Instant now = Instant.now();
        RequestStatus from = req.getStatus();
        req.setStatus(RequestStatus.CLOSED);
        req.setClosedAt(now);
        appendHistory(req, HistoryAction.CLOSED, from, RequestStatus.CLOSED, actor, "Request closed", now);
        return DtoMapper.request(requests.save(req));
    }

    public RequestResponseDto archive(UserPrincipal principal, String id) {
        User actor = principal.getUser();
        if (actor.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only ADMIN can archive requests");
        }
        ApprovalRequest req = findActiveRequest(id);
        if (req.getStatus() != RequestStatus.CLOSED) {
            throw new BadRequestException("Only CLOSED requests can be archived");
        }
        Instant now = Instant.now();
        req.setArchived(Boolean.TRUE);
        req.setArchivedAt(now);
        appendHistory(req, HistoryAction.ARCHIVED, RequestStatus.CLOSED, RequestStatus.CLOSED, actor,
                "Request archived", now);
        return DtoMapper.request(requests.save(req));
    }

    public void delete(UserPrincipal principal, String id) {
        User actor = principal.getUser();
        ApprovalRequest req = findActiveRequest(id);
        if (actor.getRole() != Role.ADMIN && !isCreator(actor, req)) {
            throw new ForbiddenException("Only the creator or ADMIN can delete this request");
        }
        if (req.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be deleted");
        }
        Instant now = Instant.now();
        req.setDeleted(Boolean.TRUE);
        req.setDeletedAt(now);
        appendHistory(req, HistoryAction.DELETED, RequestStatus.DRAFT, RequestStatus.DRAFT, actor,
                "Soft-deleted", now);
        requests.save(req);
    }

    private ApprovalRequest findActiveRequest(String id) {
        ApprovalRequest req = requests.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (Boolean.TRUE.equals(req.getDeleted())) {
            throw new ResourceNotFoundException("Request not found");
        }
        return req;
    }

    private boolean isCreator(User actor, ApprovalRequest req) {
        return req.getCreatedBy() != null && Objects.equals(req.getCreatedBy().getUserId(), actor.getId());
    }

    private ApprovalRequest.DecisionActor actorOf(User actor) {
        return new ApprovalRequest.DecisionActor(actor.getId(), actor.getName(), ActorRole.from(actor.getRole()));
    }

    private void appendHistory(ApprovalRequest req, HistoryAction action, RequestStatus from,
                               RequestStatus to, User actor, String remarks, Instant now) {
        if (req.getHistory() == null) {
            req.setHistory(new ArrayList<>());
        }
        req.getHistory().add(new ApprovalRequest.HistoryEntry(action, from, to, actorOf(actor), remarks, now));
        req.setUpdatedAt(now);
        req.setVersion((req.getVersion() == null ? 0L : req.getVersion()) + 1L);
    }

    private PageResponseDto<RequestResponseDto> paginate(List<ApprovalRequest> list, int page, int size) {
        int from = Math.min(page * size, list.size());
        int to = Math.min(from + size, list.size());
        List<RequestResponseDto> content = list.subList(from, to).stream().map(DtoMapper::request).toList();
        int totalPages = (int) Math.ceil((double) list.size() / size);
        boolean last = page + 1 >= totalPages;
        return new PageResponseDto<>(content, page, size, list.size(), totalPages, last);
    }
}
