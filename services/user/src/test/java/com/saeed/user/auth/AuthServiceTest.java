package com.saeed.user.auth;

import com.saeed.user.auth.dto.AuthResponse;
import com.saeed.user.auth.dto.LoginRequest;
import com.saeed.user.auth.dto.SignupRequest;
import com.saeed.user.common.exception.BadCredentialsException;
import com.saeed.user.common.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthService authService;

    private User testUser;
    private UUID testId;

    @BeforeEach
    void setUp() {
        testId = UUID.randomUUID();
        // Uses the real BCrypt encoder inside AuthService
        testUser = new User("Viktor", "Bergman", Role.DOCTOR, "viktor@kth.se", "encoded_hash", "doc-fhir-1");
        testUser.setId(testId);
    }

    @Test
    void signup_whenEmailAlreadyExists_shouldThrowIllegalArgumentException() {
        SignupRequest request = new SignupRequest("Viktor", "Bergman", Role.DOCTOR, "viktor@kth.se", "pass", "doc-fhir-1");
        when(userRepository.existsByEmail("viktor@kth.se")).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> authService.signup(request));
        assertEquals("Email is already in use", ex.getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void signup_whenFhirIdAlreadyExists_shouldThrowIllegalArgumentException() {
        SignupRequest request = new SignupRequest("Viktor", "Bergman", Role.DOCTOR, "viktor@kth.se", "pass", "doc-fhir-1");
        when(userRepository.existsByEmail("viktor@kth.se")).thenReturn(false);
        when(userRepository.existsByFhirId("doc-fhir-1")).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> authService.signup(request));
        assertEquals("An account is already registered for this identity", ex.getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void signup_whenValid_shouldSaveUserAndReturnResponse() {
        SignupRequest request = new SignupRequest("Viktor", "Bergman", Role.DOCTOR, "new@kth.se", "pass123", "doc-fhir-1");
        when(userRepository.existsByEmail("new@kth.se")).thenReturn(false);
        when(userRepository.existsByFhirId("doc-fhir-1")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(testId);
            return u;
        });

        AuthResponse response = authService.signup(request);

        assertNotNull(response);
        assertEquals(testId, response.id());
        assertEquals("Viktor", response.firstName());
        assertEquals(Role.DOCTOR, response.role());
        verify(userRepository).save(any(User.class));
    }

    @Test
    void login_whenEmailNotFound_shouldThrowBadCredentialsException() {
        LoginRequest request = new LoginRequest("unknown@kth.se", "pass");
        when(userRepository.findByEmail("unknown@kth.se")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> authService.login(request));
    }
}
