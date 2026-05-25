package com.upimesh.security;

import com.upimesh.dto.AuthDtos.LoginRequest;
import com.upimesh.dto.AuthDtos.LoginResponse;
import com.upimesh.dto.AuthDtos.RegisterRequest;
import com.upimesh.model.entity.User;
import com.upimesh.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public LoginResponse login(LoginRequest req) {
        User u = users.findByUsername(req.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));
        if (!u.isEnabled() || !encoder.matches(req.getPassword(), u.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }
        return LoginResponse.builder()
                .accessToken(jwt.generate(u.getUsername(), u.getRole()))
                .refreshToken(jwt.generateRefresh(u.getUsername()))
                .username(u.getUsername())
                .role(u.getRole())
                .expiresInSeconds(jwt.expiresInSeconds())
                .build();
    }

    public LoginResponse register(RegisterRequest req) {
        if (users.findByUsername(req.getUsername()).isPresent()) {
            throw new IllegalArgumentException("Username already taken");
        }
        User u = User.builder()
                .username(req.getUsername())
                .passwordHash(encoder.encode(req.getPassword()))
                .role("USER")
                .enabled(true)
                .build();
        users.save(u);
        return LoginResponse.builder()
                .accessToken(jwt.generate(u.getUsername(), u.getRole()))
                .refreshToken(jwt.generateRefresh(u.getUsername()))
                .username(u.getUsername())
                .role(u.getRole())
                .expiresInSeconds(jwt.expiresInSeconds())
                .build();
    }

    public LoginResponse refresh(String refreshToken) {
        if (!jwt.isValid(refreshToken)) throw new IllegalArgumentException("Invalid refresh token");
        String username = jwt.extractUsername(refreshToken);
        User u = users.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User no longer exists"));
        return LoginResponse.builder()
                .accessToken(jwt.generate(u.getUsername(), u.getRole()))
                .refreshToken(jwt.generateRefresh(u.getUsername()))
                .username(u.getUsername())
                .role(u.getRole())
                .expiresInSeconds(jwt.expiresInSeconds())
                .build();
    }
}
