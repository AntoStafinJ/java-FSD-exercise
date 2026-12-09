package com.training.userregistration.service;

import com.training.userregistration.dto.RegisterRequest;
import com.training.userregistration.dto.UpdateUserRequest;
import com.training.userregistration.dto.UserResponse;
import com.training.userregistration.exception.DuplicateEmailException;
import com.training.userregistration.exception.ResourceNotFoundException;
import com.training.userregistration.model.Status;
import com.training.userregistration.model.User;
import com.training.userregistration.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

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

    private RegisterRequest sampleRegister(String email) {
        RegisterRequest req = new RegisterRequest();
        req.setFirstName(" Arun ");
        req.setLastName(" Kumar ");
        req.setEmail(email);
        req.setPassword("StrongPass123");
        req.setMobileNumber("9876543210");
        return req;
    }

    @Test
    void registerCreatesUserAndNormalizesFields() {
        when(userRepository.existsByEmailIgnoreCase("arun@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId("675a1f2b9c8e7d6a5b4c3d2e");
            return u;
        });

        UserResponse res = userService.register(sampleRegister("  ARUN@Example.COM "));

        assertEquals("675a1f2b9c8e7d6a5b4c3d2e", res.id());
        assertEquals("Arun", res.firstName());
        assertEquals("Kumar", res.lastName());
        assertEquals("arun@example.com", res.email());
        assertEquals("9876543210", res.mobileNumber());
        assertEquals(Status.ACTIVE, res.status());
    }

    @Test
    void registerRejectsDuplicateEmailCaseInsensitive() {
        when(userRepository.existsByEmailIgnoreCase("arun@example.com")).thenReturn(true);

        assertThrows(DuplicateEmailException.class,
                () -> userService.register(sampleRegister("ARUN@EXAMPLE.COM")));
        verify(userRepository, never()).save(any());
    }

    @Test
    void crudOperationsWorkEndToEnd() {
        User savedUser = new User("Arun", "Kumar", "arun@example.com", "hashed", "9876543210", Status.ACTIVE);
        savedUser.setId("id-1");

        when(userRepository.findAll()).thenReturn(List.of(savedUser));
        when(userRepository.findById("id-1")).thenReturn(Optional.of(savedUser));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("arun.raj@example.com", "id-1")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<UserResponse> all = userService.getAllUsers();
        assertEquals(1, all.size());

        UserResponse fetched = userService.getUserById("id-1");
        assertEquals("arun@example.com", fetched.email());

        UpdateUserRequest update = new UpdateUserRequest();
        update.setFirstName("Arun Raj");
        update.setLastName("Kumar");
        update.setEmail("arun.raj@example.com");
        update.setMobileNumber("9123456789");
        update.setStatus(Status.INACTIVE);

        UserResponse updated = userService.updateUser("id-1", update);
        assertEquals("Arun Raj", updated.firstName());
        assertEquals("arun.raj@example.com", updated.email());
        assertEquals(Status.INACTIVE, updated.status());

        userService.deleteUser("id-1");
        verify(userRepository).delete(savedUser);
    }

    @Test
    void updateRejectsEmailOwnedByAnotherUser() {
        User existing = new User("Arun", "Kumar", "arun@example.com", "hashed", "9876543210", Status.ACTIVE);
        existing.setId("id-1");
        when(userRepository.findById("id-1")).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("priya@example.com", "id-1")).thenReturn(true);

        UpdateUserRequest update = new UpdateUserRequest();
        update.setFirstName("Arun");
        update.setLastName("Kumar");
        update.setEmail("priya@example.com");
        update.setMobileNumber("9876543210");

        assertThrows(DuplicateEmailException.class, () -> userService.updateUser("id-1", update));
    }

    @Test
    void missingUserThrowsNotFound() {
        when(userRepository.findById("missing-id")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById("missing-id"));
        assertThrows(ResourceNotFoundException.class, () -> userService.deleteUser("missing-id"));
    }
}
