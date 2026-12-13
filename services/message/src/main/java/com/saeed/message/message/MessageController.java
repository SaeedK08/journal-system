package com.saeed.message.message;

import com.saeed.message.common.security.CurrentUser;
import com.saeed.message.message.dto.MessageResponse;
import com.saeed.message.message.dto.Recipient;
import com.saeed.message.message.dto.ReplyRequest;
import com.saeed.message.message.dto.SendMessageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/messages")
public class MessageController {
    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @PostMapping
    public ResponseEntity<MessageResponse> sendMessage(
            @RequestBody SendMessageRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(messageService.sendMessage(currentUser, request));
    }

    @PostMapping("/{messageId}/reply")
    public ResponseEntity<MessageResponse> reply(
            @PathVariable UUID messageId,
            @RequestBody ReplyRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(messageService.reply(currentUser, messageId, request));
    }

    @GetMapping("/inbox")
    public ResponseEntity<List<MessageResponse>> getInbox(
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.ok(messageService.getInbox(currentUser.id()));
    }

    @GetMapping("/sent")
    public ResponseEntity<List<MessageResponse>> getSent(
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.ok(messageService.getSent(currentUser.id()));
    }

    @GetMapping("/conversations/{conversationId}")
    public ResponseEntity<List<MessageResponse>> getConversation(
            @PathVariable UUID conversationId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.ok(messageService.getConversation(conversationId, currentUser));
    }

    @GetMapping("/recipients")
    public ResponseEntity<List<Recipient>> getRecipients(
            @AuthenticationPrincipal Jwt jwt
    ) {
        CurrentUser currentUser = CurrentUser.fromJwt(jwt);
        return ResponseEntity.ok(messageService.getRecipients(currentUser));
    }
}
