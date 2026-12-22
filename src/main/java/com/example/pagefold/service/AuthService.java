package com.example.pagefold.service;

import com.example.pagefold.dto.AuthResponse;
import com.example.pagefold.dto.LoginRequest;
import com.example.pagefold.dto.RegisterRequest;
import com.example.pagefold.dto.UserProfile;
import com.example.pagefold.exception.ConflictException;
import com.example.pagefold.exception.ResourceNotFoundException;
import com.example.pagefold.model.Role;
import com.example.pagefold.model.User;
import com.example.pagefold.repository.UserRepository;
import com.example.pagefold.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with email " + email + " already exists");
        }
        // Anyone who registers is a USER. Admins can only be created directly in the database.
        User user = users.save(new User(request.name().trim(), email,
                passwordEncoder.encode(request.password()), Role.USER));
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normalize(request.email());
        // Throws BadCredentialsException when the email or password is wrong
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserProfile me(String email) {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        return new UserProfile(user.getName(), user.getEmail(), user.getRole());
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(jwtService.generateToken(user.getEmail(), user.getRole()),
                user.getName(), user.getEmail(), user.getRole());
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
