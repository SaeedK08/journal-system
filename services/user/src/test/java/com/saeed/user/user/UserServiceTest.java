package com.saeed.user.user;

import com.saeed.user.auth.User;
import com.saeed.user.auth.UserRepository;
import com.saeed.user.common.exception.ForbiddenException;
import com.saeed.user.common.security.CurrentUser;
import com.saeed.user.common.security.Role;
import com.saeed.user.user.dto.RecipientResponse;
import com.saeed.user.user.dto.SyncedUserResponse;
import com.saeed.user.user.dto.UserResponse;
import com.saeed.user.user.event.UserEventPublisher;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserEventPublisher userEventPublisher;

    @InjectMocks
    private UserService userService;

    private UUID doctorId;
    private User doctorUser;

    @BeforeEach
    void setUp() {
        doctorId = UUID.randomUUID();
        doctorUser = new User("Viktor", "Bergman", Role.DOCTOR, "viktor@kth.se", "hash", "doc-fhir-1");
        doctorUser.setId(doctorId);
    }

    @Test
    void getUserById_whenUserExists_shouldReturnUserResponse() {
        when(userRepository.findById(doctorId)).thenReturn(Optional.of(doctorUser));

        UserResponse response = userService.getUserById(doctorId);

        assertNotNull(response);
        assertEquals(doctorId, response.id());
        assertEquals("Viktor", response.firstName());
        assertEquals(Role.DOCTOR, response.role());
    }

    @Test
    void getUserById_whenUserDoesNotExist_shouldThrowEntityNotFoundException() {
        UUID unknownId = UUID.randomUUID();
        when(userRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> userService.getUserById(unknownId));
    }

    @Test
    void getRecipients_whenCurrentUserIsNull_shouldThrowForbiddenException() {
        assertThrows(ForbiddenException.class, () -> userService.getRecipients(null));
        verify(userRepository, never()).findAllByRoleIn(any());
    }

    @Test
    void getRecipients_whenCallerIsDoctor_shouldThrowForbiddenException() {
        CurrentUser doctorCurrentUser = new CurrentUser(doctorId, Role.DOCTOR, "doc-fhir-1");

        assertThrows(ForbiddenException.class, () -> userService.getRecipients(doctorCurrentUser));
        verify(userRepository, never()).findAllByRoleIn(any());
    }

    @Test
    void getRecipients_whenCallerIsPatient_shouldReturnDoctorsAndStaff() {
        CurrentUser patientUser = new CurrentUser(UUID.randomUUID(), Role.PATIENT, "patient-fhir-1");
        when(userRepository.findAllByRoleIn(List.of(Role.DOCTOR, Role.STAFF))).thenReturn(List.of(doctorUser));

        List<RecipientResponse> recipients = userService.getRecipients(patientUser);

        assertNotNull(recipients);
        assertEquals(1, recipients.size());
        assertEquals("Viktor", recipients.getFirst().firstName());
    }

    @Test
    void syncUser_whenUserDoesNotExist_shouldCreateWithKeycloakId() {
        CurrentUser currentUser = new CurrentUser(doctorId, Role.DOCTOR, "doc-fhir-1", "Viktor", "Bergman", "viktor@kth.se");
        when(userRepository.findById(doctorId)).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        SyncedUserResponse synced = userService.syncUser(currentUser);

        assertEquals(doctorId, synced.id());
        assertEquals("Viktor", synced.firstName());
        assertEquals("Bergman", synced.lastName());
        assertEquals(Role.DOCTOR, synced.role());
        assertEquals("doc-fhir-1", synced.fhirId());
        verify(userRepository).save(any(User.class));
        verify(userEventPublisher).publishUserSynced(new UserResponse(doctorId, "Viktor", "Bergman", Role.DOCTOR));
    }

    @Test
    void syncUser_whenUserAlreadyExists_shouldUpdateProfileFields() {
        CurrentUser updatedClaims = new CurrentUser(doctorId, Role.DOCTOR, "doc-fhir-2", "Viktor", "Lind", "viktor.lind@kth.se");
        when(userRepository.findById(doctorId)).thenReturn(Optional.of(doctorUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        SyncedUserResponse synced = userService.syncUser(updatedClaims);

        assertEquals(doctorId, synced.id());
        assertEquals("Lind", synced.lastName());
        assertEquals("doc-fhir-2", synced.fhirId());
        assertEquals("viktor.lind@kth.se", doctorUser.getEmail());
        verify(userRepository).save(doctorUser);
        verify(userEventPublisher).publishUserSynced(new UserResponse(doctorId, "Viktor", "Lind", Role.DOCTOR));
    }
}
