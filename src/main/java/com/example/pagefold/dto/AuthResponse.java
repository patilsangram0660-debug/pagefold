package com.example.pagefold.dto;

import com.example.pagefold.model.Role;

public record AuthResponse(String token, String name, String email, Role role) {
}
