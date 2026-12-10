package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.DuplicateResourceException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, new BCryptPasswordEncoder());
    }

    @Test
    void createUserHashesPasswordAndReturnsSafeDto() {
        when(userRepository.existsByEmailIgnoreCase("asha@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId("6744b0a1f1a2b3c4d5e6f004");
            return u;
        });

        UserResponseDto dto = userService.createUser(
                new CreateUserDto("Asha Nair", " ASHA@Example.COM ", "StrongPass123", Role.USER));

        assertEquals("6744b0a1f1a2b3c4d5e6f004", dto.id());
        assertEquals("asha@example.com", dto.email());
        assertEquals(Role.USER, dto.role());
        assertTrue(dto.active());
    }

    @Test
    void duplicateEmailThrowsConflict() {
        when(userRepository.existsByEmailIgnoreCase("asha@example.com")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () ->
                userService.createUser(new CreateUserDto("Asha", "asha@example.com", "StrongPass123", Role.USER)));
        verify(userRepository, never()).save(any());
    }

    @Test
    void toggleActiveStatusAndRejectInactiveUser() {
        User user = new User("Sneha Patel", "sneha@example.com", "hash", Role.USER, true, 0,
                null, Instant.now(), Instant.now(), 1);
        user.setId("6744b0a1f1a2b3c4d5e6f006");

        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f006")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponseDto updated = userService.updateActiveStatus("6744b0a1f1a2b3c4d5e6f006", false);
        assertFalse(updated.active());

        assertThrows(BadRequestException.class, () ->
                userService.findActiveUserOrThrow("6744b0a1f1a2b3c4d5e6f006", "Creator"));
    }

    @Test
    void listAndMissingUserLookup() {
        User asha = new User("Asha Nair", "asha@example.com", "hash", Role.USER, true, 1,
                null, Instant.now(), Instant.now(), 1);
        asha.setId("6744b0a1f1a2b3c4d5e6f004");

        when(userRepository.findAll()).thenReturn(List.of(asha));
        assertEquals(1, userService.getAllUsers().size());

        when(userRepository.findById("missing")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById("missing"));
    }
}
