package com.training.userregistration.service;

import com.training.userregistration.dto.RegisterRequest;
import com.training.userregistration.dto.UpdateUserRequest;
import com.training.userregistration.dto.UserResponse;
import com.training.userregistration.exception.DuplicateEmailException;
import com.training.userregistration.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UserServiceTest {

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(new BCryptPasswordEncoder());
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
        UserResponse res = userService.register(sampleRegister("  ARUN@Example.COM "));

        assertEquals(1, res.id());
        assertEquals("Arun", res.firstName());
        assertEquals("Kumar", res.lastName());
        assertEquals("arun@example.com", res.email());
        assertEquals("9876543210", res.mobileNumber());
    }

    @Test
    void registerRejectsDuplicateEmailCaseInsensitive() {
        userService.register(sampleRegister("arun@example.com"));

        assertThrows(DuplicateEmailException.class,
                () -> userService.register(sampleRegister("ARUN@EXAMPLE.COM")));
    }

    @Test
    void crudOperationsWorkEndToEnd() {
        userService.register(sampleRegister("arun@example.com"));
        userService.register(sampleRegister("priya@example.com"));

        List<UserResponse> all = userService.getAllUsers();
        assertEquals(2, all.size());

        UserResponse fetched = userService.getUserById(1);
        assertEquals("arun@example.com", fetched.email());

        UpdateUserRequest update = new UpdateUserRequest();
        update.setFirstName("Arun Raj");
        update.setLastName("Kumar");
        update.setEmail("arun.raj@example.com");
        update.setMobileNumber("9123456789");

        UserResponse updated = userService.updateUser(1, update);
        assertEquals("Arun Raj", updated.firstName());
        assertEquals("arun.raj@example.com", updated.email());

        userService.deleteUser(1);
        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(1));
        assertEquals(1, userService.getAllUsers().size());
    }

    @Test
    void updateRejectsEmailOwnedByAnotherUser() {
        userService.register(sampleRegister("arun@example.com"));
        userService.register(sampleRegister("priya@example.com"));

        UpdateUserRequest update = new UpdateUserRequest();
        update.setFirstName("Arun");
        update.setLastName("Kumar");
        update.setEmail("priya@example.com");
        update.setMobileNumber("9876543210");

        assertThrows(DuplicateEmailException.class, () -> userService.updateUser(1, update));
    }

    @Test
    void missingUserThrowsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(99));
        assertThrows(ResourceNotFoundException.class, () -> userService.deleteUser(99));
    }
}
