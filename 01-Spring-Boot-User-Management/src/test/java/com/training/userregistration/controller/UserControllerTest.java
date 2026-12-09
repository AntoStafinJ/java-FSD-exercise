package com.training.userregistration.controller;

import com.training.userregistration.dto.RegisterRequest;
import com.training.userregistration.dto.UpdateUserRequest;
import com.training.userregistration.dto.UserResponse;
import com.training.userregistration.exception.DuplicateEmailException;
import com.training.userregistration.exception.ResourceNotFoundException;
import com.training.userregistration.model.Status;
import com.training.userregistration.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    private static final String VALID_REGISTER_JSON = """
            {
              "firstName": "Arun",
              "lastName": "Kumar",
              "email": "arun@example.com",
              "password": "StrongPass123",
              "mobileNumber": "9876543210"
            }
            """;

    @Test
    void fullCrudLifecycleWorks() throws Exception {
        UserResponse created = new UserResponse("675a1f2b9c8e7d6a5b4c3d2e", "Arun", "Kumar", "arun@example.com", "9876543210", Status.ACTIVE);
        UserResponse updated = new UserResponse("675a1f2b9c8e7d6a5b4c3d2e", "Arun Raj", "Kumar", "arun@example.com", "9876543210", Status.INACTIVE);

        when(userService.register(any(RegisterRequest.class))).thenReturn(created);
        when(userService.getAllUsers()).thenReturn(List.of(created));
        when(userService.getUserById("675a1f2b9c8e7d6a5b4c3d2e")).thenReturn(created);
        when(userService.updateUser(eq("675a1f2b9c8e7d6a5b4c3d2e"), any(UpdateUserRequest.class))).thenReturn(updated);
        doNothing().when(userService).deleteUser("675a1f2b9c8e7d6a5b4c3d2e");

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value("675a1f2b9c8e7d6a5b4c3d2e"))
                .andExpect(jsonPath("$.data.firstName").value("Arun"))
                .andExpect(jsonPath("$.data.email").value("arun@example.com"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        mockMvc.perform(get("/api/users/675a1f2b9c8e7d6a5b4c3d2e"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Arun"));

        String updateJson = """
                {
                  "firstName": "Arun Raj",
                  "lastName": "Kumar",
                  "email": "arun@example.com",
                  "mobileNumber": "9876543210",
                  "status": "INACTIVE"
                }
                """;
        mockMvc.perform(put("/api/users/675a1f2b9c8e7d6a5b4c3d2e")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Arun Raj"))
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mockMvc.perform(delete("/api/users/675a1f2b9c8e7d6a5b4c3d2e"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void missingUserReturnsNotFound() throws Exception {
        when(userService.getUserById("unknown")).thenThrow(new ResourceNotFoundException("User not found with id: unknown"));

        mockMvc.perform(get("/api/users/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception {
        when(userService.register(any(RegisterRequest.class)))
                .thenThrow(new DuplicateEmailException("An account with this email already exists"));

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void invalidPayloadReturnsBadRequest() throws Exception {
        String invalidJson = """
                {
                  "firstName": "",
                  "lastName": "Kumar",
                  "email": "not-an-email",
                  "password": "short",
                  "mobileNumber": "12345"
                }
                """;

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.details.firstName").exists())
                .andExpect(jsonPath("$.details.email").exists())
                .andExpect(jsonPath("$.details.password").exists())
                .andExpect(jsonPath("$.details.mobileNumber").exists());
    }
}
