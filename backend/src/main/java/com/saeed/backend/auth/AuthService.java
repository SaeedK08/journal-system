package com.saeed.backend.auth;


import com.saeed.backend.auth.dto.AuthResponse;
import com.saeed.backend.auth.dto.LoginRequest;
import com.saeed.backend.auth.dto.SignupRequest;
import com.saeed.backend.common.exception.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public AuthResponse signup(SignupRequest signupRequest) {
        if (userRepository.existsByEmail(signupRequest.email())) {
            throw new IllegalArgumentException("Email is already in use");
        }
        if (userRepository.existsByFhirId(signupRequest.fhirId())) {
            throw new IllegalArgumentException("An account is already registered for this identity");
        }
        User user = userRepository.save(new User(
                signupRequest.firstName(),
                signupRequest.lastName(),
                signupRequest.role(),
                signupRequest.email(),
                passwordEncoder.encode(signupRequest.password()),
                signupRequest.fhirId()
        ));
        return toResponse(user);
    }

    public AuthResponse login(LoginRequest loginRequest) {
        User user  = userRepository.findByEmail(loginRequest.email())
                .filter(u -> passwordEncoder.matches(loginRequest.password(), u.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        return toResponse(user);
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole(),
                user.getFhirId()
        );
    }
}
