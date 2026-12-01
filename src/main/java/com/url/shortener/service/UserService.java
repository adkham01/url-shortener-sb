package com.url.shortener.service;

import com.url.shortener.dtos.LoginRequest;
import com.url.shortener.dtos.RegisterRequest;
import com.url.shortener.dtos.UserResponse;
import com.url.shortener.exception.ApiException;
import com.url.shortener.models.User;
import com.url.shortener.repository.UserRepository;
import com.url.shortener.security.jwt.JwtAuthenticationResponse;
import com.url.shortener.security.jwt.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;

    public UserResponse registerUser(RegisterRequest request) {
        if (repository.existsByUsername(request.username())) {
            throw ApiException.conflict("Username is already taken");
        }
        if (repository.existsByEmail(request.email())) {
            throw ApiException.conflict("Email is already registered");
        }
        User user = new User();
        user.setUsername(request.username());
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        try {
            User saved = repository.save(user);
            return new UserResponse(saved.getId(), saved.getUsername(), saved.getEmail());
        } catch (DataIntegrityViolationException e) {
            // Another request registered the same username or email at the same time.
            throw ApiException.conflict("Username or email is already registered");
        }
    }

    /** Throws an AuthenticationException, returned as 401, when the credentials are wrong. */
    public JwtAuthenticationResponse authenticateUser(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
        UserDetailsImpl user = (UserDetailsImpl) authentication.getPrincipal();
        return new JwtAuthenticationResponse(jwtUtils.generateToken(user));
    }
}
