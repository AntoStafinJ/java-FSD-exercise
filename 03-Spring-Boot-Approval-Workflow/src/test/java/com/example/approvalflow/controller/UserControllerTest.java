package com.example.approvalflow.controller;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void userEndpointsReturnSafeApiResponses() throws Exception {
        UserResponseDto asha = new UserResponseDto(
                "6744b0a1f1a2b3c4d5e6f004", "Asha Nair", "asha@approvalflow.local", Role.USER, true, 2);
        UserResponseDto deactivated = new UserResponseDto(
                "6744b0a1f1a2b3c4d5e6f004", "Asha Nair", "asha@approvalflow.local", Role.USER, false, 2);

        when(userService.getAllUsers()).thenReturn(List.of(asha));
        when(userService.getUserById("6744b0a1f1a2b3c4d5e6f004")).thenReturn(asha);
        when(userService.createUser(any(CreateUserDto.class))).thenReturn(asha);
        when(userService.updateActiveStatus("6744b0a1f1a2b3c4d5e6f004", false)).thenReturn(deactivated);
        when(userService.getUserById("unknown")).thenThrow(new ResourceNotFoundException("User not found"));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist());

        mockMvc.perform(get("/api/users/6744b0a1f1a2b3c4d5e6f004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Asha Nair"));

        mockMvc.perform(patch("/api/users/6744b0a1f1a2b3c4d5e6f004/active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(get("/api/users/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(404));
    }
}
