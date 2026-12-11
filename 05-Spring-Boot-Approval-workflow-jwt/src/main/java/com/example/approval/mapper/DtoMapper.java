package com.example.approval.mapper;

import com.example.approval.dto.request.DecisionResponseDto;
import com.example.approval.dto.request.HistoryEntryResponseDto;
import com.example.approval.dto.request.RequestActorDto;
import com.example.approval.dto.request.RequestResponseDto;
import com.example.approval.dto.request.SlaResponseDto;
import com.example.approval.dto.user.UserResponseDto;
import com.example.approval.model.ApprovalRequest;
import com.example.approval.model.User;
import java.util.List;

/** Converts MongoDB documents (model) into safe API responses (dto). */
public final class DtoMapper {

    private DtoMapper() {
    }

    public static UserResponseDto user(User u) {
        return new UserResponseDto(
                u.getId(),
                u.getName(),
                u.getEmail(),
                u.getRole(),
                Boolean.TRUE.equals(u.getActive()),
                u.getActiveRequestCount());
    }

    public static RequestResponseDto request(ApprovalRequest r) {
        return new RequestResponseDto(
                r.getId(),
                r.getRequestNo(),
                r.getTitle(),
                r.getDescription(),
                r.getCategory(),
                r.getPriority(),
                r.getStatus(),
                snapshot(r.getCreatedBy()),
                snapshot(r.getAssignedReviewer()),
                r.getSubmittedAt(),
                sla(r.getSla()),
                r.getEscalatedAt(),
                decision(r.getDecision()),
                r.getClosedAt(),
                Boolean.TRUE.equals(r.getArchived()),
                r.getArchivedAt(),
                Boolean.TRUE.equals(r.getDeleted()),
                r.getDeletedAt(),
                history(r.getHistory()),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                r.getVersion());
    }

    private static RequestActorDto snapshot(ApprovalRequest.UserSnapshot s) {
        if (s == null) {
            return null;
        }
        return new RequestActorDto(s.getUserId(), s.getName(), s.getRole());
    }

    private static RequestActorDto actor(ApprovalRequest.DecisionActor a) {
        if (a == null) {
            return null;
        }
        return new RequestActorDto(a.getUserId(), a.getName(), a.getRole());
    }

    private static SlaResponseDto sla(ApprovalRequest.SlaInfo s) {
        if (s == null) {
            return null;
        }
        return new SlaResponseDto(s.getDueAt(), s.getBreached(), s.getBreachedAt());
    }

    private static DecisionResponseDto decision(ApprovalRequest.Decision d) {
        if (d == null) {
            return null;
        }
        return new DecisionResponseDto(d.getOutcome(), actor(d.getBy()), d.getReason(), d.getAt());
    }

    private static List<HistoryEntryResponseDto> history(List<ApprovalRequest.HistoryEntry> entries) {
        if (entries == null) {
            return List.of();
        }
        return entries.stream()
                .map(h -> new HistoryEntryResponseDto(
                        h.getAction(),
                        h.getFromStatus(),
                        h.getToStatus(),
                        actor(h.getPerformedBy()),
                        h.getRemarks(),
                        h.getAt()))
                .toList();
    }
}
