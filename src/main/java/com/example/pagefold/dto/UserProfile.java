package com.example.pagefold.dto;

import com.example.pagefold.model.Role;

public record UserProfile(String name, String email, Role role) {
}
