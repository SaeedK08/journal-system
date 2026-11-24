package com.saeed.user.user;

import com.saeed.user.auth.User;
import com.saeed.user.auth.UserRepository;
import com.saeed.user.common.exception.ForbiddenException;
import com.saeed.user.common.security.CurrentUser;
import com.saeed.user.common.security.Role;
import com.saeed.user.user.dto.RecipientResponse;
import com.saeed.user.user.dto.UserResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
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
