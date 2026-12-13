package com.saeed.user.user;

import com.saeed.user.common.security.CurrentUser;
import com.saeed.user.user.dto.RecipientResponse;
import com.saeed.user.user.dto.SyncedUserResponse;
import com.saeed.user.user.dto.UserResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/sync")
    public ResponseEntity<SyncedUserResponse> syncCurrentUser(@AuthenticationPrincipal Jwt jwt) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.ok(userService.syncUser(currentUser));
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        return ResponseEntity.ok(userService.getUserById(id));
    }

    @GetMapping("/recipients")
    public ResponseEntity<List<RecipientResponse>> getRecipients(
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.ok(userService.getRecipients(currentUser));
    }
}
