package com.example.approval.service;

import com.example.approval.dto.auth.LoginRequestDto;
import com.example.approval.dto.auth.RegisterRequestDto;
import com.example.approval.exception.BadRequestException;
import com.example.approval.model.User;
import com.example.approval.model.enums.Role;
import com.example.approval.repository.UserRepository;
import com.example.approval.security.UserPrincipal;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
    }

    public User register(RegisterRequestDto dto) {
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("Email is already registered");
        }
        Instant now = Instant.now();
        User u = new User();
        u.setName(dto.name().trim());
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(dto.password()));
        u.setRole(Role.USER);
        u.setActive(Boolean.TRUE);
        u.setActiveRequestCount(0);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        u.setVersion(0L);
        return users.save(u);
    }

    public User login(LoginRequestDto dto) {
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, dto.password()));
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        User user = principal.getUser();
        user.setLastLoginAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        return users.save(user);
    }
}
