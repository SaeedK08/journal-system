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
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class UserService {
    private static final String KEYCLOAK_MANAGED_PASSWORD = "KEYCLOAK_MANAGED";

    private final UserRepository userRepository;
    private final UserEventPublisher userEventPublisher;

    public UserService(UserRepository userRepository,  UserEventPublisher userEventPublisher) {
        this.userRepository = userRepository;
        this.userEventPublisher = userEventPublisher;
    }

    public SyncedUserResponse syncUser(CurrentUser currentUser) {
        User user = userRepository.findById(currentUser.id())
                .map(existing -> {
                    existing.setFirstName(currentUser.firstName());
                    existing.setLastName(currentUser.lastName());
                    existing.setEmail(currentUser.email());
                    existing.setRole(currentUser.role());
                    existing.setFhirId(currentUser.fhirId());
                    return existing;
                })
                .orElseGet(() -> new User(
                        currentUser.id(),
                        currentUser.firstName(),
                        currentUser.lastName(),
                        currentUser.role(),
                        currentUser.email(),
                        KEYCLOAK_MANAGED_PASSWORD,
                        currentUser.fhirId()
                ));

        User saved = userRepository.save(user);

        userEventPublisher.publishUserSynced(
                new UserResponse(
                        saved.getId(),
                        saved.getFirstName(),
                        saved.getLastName(),
                        saved.getRole()
                )
        );

        return new SyncedUserResponse(
                saved.getId(),
                saved.getFirstName(),
                saved.getLastName(),
                saved.getRole(),
                saved.getFhirId()
        );
    }

    public UserResponse getUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + id));
        return new UserResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole()
        );
    }

    public List<RecipientResponse> getRecipients(CurrentUser currentUser) {
        if (currentUser == null || currentUser.role() != Role.PATIENT) {
            throw new ForbiddenException("Only patients can query available recipients");
        }

        return userRepository.findAllByRoleIn(List.of(Role.DOCTOR, Role.STAFF))
                .stream()
                .map(u -> new RecipientResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getRole()))
                .toList();
    }
}
