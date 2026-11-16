package com.saeed.backend.message;

import com.saeed.backend.common.security.CurrentUser;
import com.saeed.backend.message.dto.MessageResponse;
import com.saeed.backend.message.dto.Recipient;
import com.saeed.backend.message.dto.ReplyRequest;
import com.saeed.backend.message.dto.SendMessageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(messageService.sendMessage(currentUser, request));
    }

    @PostMapping("/{messageId}/reply")
    public ResponseEntity<MessageResponse> reply(
            @PathVariable UUID messageId,
            @RequestBody ReplyRequest request,
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(messageService.reply(currentUser, messageId, request));
    }

    @GetMapping("/inbox")
    public ResponseEntity<List<MessageResponse>> getInbox(
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.ok(messageService.getInbox(currentUser.id()));
    }

    @GetMapping("/sent")
    public ResponseEntity<List<MessageResponse>> getSent(
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.ok(messageService.getSent(currentUser.id()));
    }

    @GetMapping("/conversations/{conversationId}")
    public ResponseEntity<List<MessageResponse>> getConversation(
            @PathVariable UUID conversationId,
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.ok(messageService.getConversation(conversationId, currentUser));
    }

    @GetMapping("/recipients")
    public ResponseEntity<List<Recipient>> getRecipients(
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        return ResponseEntity.ok(messageService.getRecipients(currentUser));
    }
}
