package com.saeed.user.user;

import com.saeed.user.common.security.CurrentUser;
import com.saeed.user.user.dto.RecipientResponse;
import com.saeed.user.user.dto.UserResponse;
import org.springframework.http.ResponseEntity;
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

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        return ResponseEntity.ok(userService.getUserById(id));
    }

    @GetMapping("/recipients")
    public ResponseEntity<List<RecipientResponse>> getRecipients(
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.ok(userService.getRecipients(currentUser));
    }
}
