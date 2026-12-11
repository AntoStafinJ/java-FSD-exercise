package com.example.approval.service;

import com.example.approval.dto.common.PageResponseDto;
import com.example.approval.dto.user.CreateUserRequestDto;
import com.example.approval.dto.user.UpdateUserRequestDto;
import com.example.approval.dto.user.UpdateUserStatusDto;
import com.example.approval.dto.user.UserResponseDto;
import com.example.approval.exception.BadRequestException;
import com.example.approval.exception.ResourceNotFoundException;
import com.example.approval.mapper.DtoMapper;
import com.example.approval.model.User;
import com.example.approval.repository.UserRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public User create(CreateUserRequestDto dto) {
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("Email is already registered");
        }
        Instant now = Instant.now();
        User u = new User();
        u.setName(dto.name().trim());
        u.setEmail(email);
        u.setRole(dto.role());
        u.setActive(Boolean.TRUE);
        u.setActiveRequestCount(0);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        u.setVersion(0);
        return users.save(u);
    }

    public PageResponseDto<UserResponseDto> list(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<User> all = users.findAll().stream()
                .sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        int from = Math.min(safePage * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        List<UserResponseDto> content = all.subList(from, to).stream().map(DtoMapper::user).toList();
        int totalPages = (int) Math.ceil((double) all.size() / safeSize);
        boolean last = safePage + 1 >= totalPages;
        return new PageResponseDto<>(content, safePage, safeSize, all.size(), totalPages, last);
    }

    public User get(String id) {
        return users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    public User update(String id, UpdateUserRequestDto dto) {
        User u = get(id);
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        users.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new BadRequestException("Email is already registered");
            }
        });
        u.setName(dto.name().trim());
        u.setEmail(email);
        u.setUpdatedAt(Instant.now());
        u.setVersion((u.getVersion() == null ? 0 : u.getVersion()) + 1);
        return users.save(u);
    }

    public User updateStatus(String id, UpdateUserStatusDto dto) {
        User u = get(id);
        u.setActive(dto.active());
        u.setUpdatedAt(Instant.now());
        u.setVersion((u.getVersion() == null ? 0 : u.getVersion()) + 1);
        return users.save(u);
    }
}
