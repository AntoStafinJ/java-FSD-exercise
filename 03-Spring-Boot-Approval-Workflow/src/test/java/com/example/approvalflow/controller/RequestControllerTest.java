package com.example.approvalflow.controller;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.service.RequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RequestController.class)
class RequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RequestService requestService;

    private RequestResponseDto sampleResponse(RequestStatus status) {
        return new RequestResponseDto(
                "6744c0a1f1a2b3c4d5e6f703",
                "REQ-2026-000003",
                "New monitor for design team",
                "A 27-inch monitor for the design workstation.",
                RequestCategory.IT,
                RequestPriority.MEDIUM,
                status,
                new ApprovalRequest.UserSnapshot("6744b0a1f1a2b3c4d5e6f004", "Asha Nair"),
                new ApprovalRequest.UserSnapshot("6744b0a1f1a2b3c4d5e6f002", "Ravi Kumar"),
                Instant.now(),
                null,
                null,
                null,
                null,
                false,
                null,
                List.of(),
                Instant.now(),
                Instant.now(),
                1
        );
    }

    @Test
    void requestWorkflowEndpointsWork() throws Exception {
        RequestResponseDto draft = sampleResponse(RequestStatus.DRAFT);
        RequestResponseDto pending = sampleResponse(RequestStatus.PENDING);
        RequestResponseDto approved = sampleResponse(RequestStatus.APPROVED);

        when(requestService.create(any(CreateRequestDto.class))).thenReturn(draft);
        when(requestService.getAll(any(), any(), any(), any(), eq(0), eq(20))).thenReturn(List.of(pending));
        when(requestService.getById("6744c0a1f1a2b3c4d5e6f703")).thenReturn(pending);
        when(requestService.getByUser("6744b0a1f1a2b3c4d5e6f004")).thenReturn(List.of(pending));
        when(requestService.submit(eq("6744c0a1f1a2b3c4d5e6f703"), any(SubmitRequestDto.class))).thenReturn(pending);
        when(requestService.approve(eq("6744c0a1f1a2b3c4d5e6f703"), any(RequestDecisionDto.class))).thenReturn(approved);
        doNothing().when(requestService).softDelete("6744c0a1f1a2b3c4d5e6f703");

        String createJson = """
                {
                  "title": "New monitor for design team",
                  "description": "A 27-inch monitor for the design workstation.",
                  "category": "IT",
                  "priority": "MEDIUM",
                  "createdByUserId": "6744b0a1f1a2b3c4d5e6f004"
                }
                """;

        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));

        mockMvc.perform(get("/api/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        mockMvc.perform(get("/api/requests/by-user/6744b0a1f1a2b3c4d5e6f004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].requestNo").value("REQ-2026-000003"));

        mockMvc.perform(post("/api/requests/6744c0a1f1a2b3c4d5e6f703/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\": \"6744b0a1f1a2b3c4d5e6f002\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(post("/api/requests/6744c0a1f1a2b3c4d5e6f703/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\": \"6744b0a1f1a2b3c4d5e6f002\", \"reason\": \"Approved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(delete("/api/requests/6744c0a1f1a2b3c4d5e6f703"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void validationAndBadRequestReturnStructuredError() throws Exception {
        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"\", \"description\": \"\", \"createdByUserId\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.title").exists());

        when(requestService.approve(eq("req-1"), any(RequestDecisionDto.class)))
                .thenThrow(new BadRequestException("User does not have REVIEWER or ADMIN role"));

        mockMvc.perform(post("/api/requests/req-1/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\": \"user-1\", \"reason\": \"test\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
