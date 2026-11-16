package com.saeed.backend.message;


import com.saeed.backend.auth.User;
import com.saeed.backend.auth.UserRepository;
import com.saeed.backend.common.exception.ForbiddenException;
import com.saeed.backend.common.security.CurrentUser;
import com.saeed.backend.common.security.Role;
import com.saeed.backend.message.dto.MessageResponse;
import com.saeed.backend.message.dto.Recipient;
import com.saeed.backend.message.dto.ReplyRequest;
import com.saeed.backend.message.dto.SendMessageRequest;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class MessageService {
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;

    public MessageService(MessageRepository messageRepository, UserRepository userRepository) {
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
    }

    public MessageResponse sendMessage(CurrentUser currentUser, SendMessageRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request body cannot be null");
        }
        if (request.recipientId() == null) {
            throw new IllegalArgumentException("Recipient cannot be null");
        }
        if (request.subject() == null || request.subject().isBlank()) {
            throw new IllegalArgumentException("Subject cannot be blank");
        }
        if (request.subject().trim().length() > 150) {
            throw new IllegalArgumentException("Subject cannot exceed 150 characters");
        }
        if (request.content() == null || request.content().isBlank()) {
            throw new IllegalArgumentException("Content cannot be blank");
        }

        // Authorization checks
        if (currentUser.role() != Role.PATIENT) {
            throw new ForbiddenException("Only patients can initiate new messages");
        }
        if (currentUser.id().equals(request.recipientId())) {
            throw new IllegalArgumentException("Cannot send message to yourself");
        }

        User recipient = userRepository.findById(request.recipientId())
                .orElseThrow(() -> new EntityNotFoundException("Recipient not found: " + request.recipientId()));

        if (recipient.getRole() != Role.DOCTOR && recipient.getRole() != Role.STAFF) {
            throw new ForbiddenException("Patients can only message clinical staff");
        }

        return toResponse(
            messageRepository.save(new Message(
                    UUID.randomUUID(),
                    currentUser.id(),
                    request.recipientId(),
                    request.subject(),
                    request.content()
            ))
        );
    }

    public MessageResponse reply(CurrentUser currentUser, UUID messageId, ReplyRequest request) {
        if (request == null || request.content() == null || request.content().isBlank()) {
            throw new IllegalArgumentException("Request body cannot be blank");
        }
        Message original = messageRepository.findById(messageId)
                .orElseThrow(() -> new EntityNotFoundException("Message not found: " + messageId));

        // Must be a participant in this message thread
        if (!currentUser.id().equals(original.getSenderId()) && !currentUser.id().equals(original.getRecipientId())) {
            throw new ForbiddenException("Not authorized to reply to this conversation");
        }

        UUID recipientId = original.getSenderId().equals(currentUser.id())
                ? original.getRecipientId()
                : original.getSenderId();

        String subject = original.getSubject().startsWith("Sv: ")
                ? original.getSubject()
                :  "Sv: " + original.getSubject();

        Message reply = new Message(
                original.getConversationId(),
                currentUser.id(),
                recipientId,
                subject,
                request.content()
        );

        Message saved = messageRepository.save(reply);
        return toResponse(saved);
    }

    public List<MessageResponse> getInbox(UUID recipientId) {
        return toResponseList(messageRepository.findByRecipientIdOrderBySentAtDesc(recipientId));
    }

    public List<MessageResponse> getSent(UUID senderId) {
        return toResponseList(messageRepository.findBySenderIdOrderBySentAtDesc(senderId));
    }

    private MessageResponse toResponse(Message message) {
        return toResponseList(List.of(message)).getFirst();
    }

    public List<MessageResponse> getConversation(UUID conversationId, CurrentUser currentUser) {
        List<Message> messages = messageRepository.findByConversationIdOrderBySentAtAsc(conversationId);
        if (messages == null || messages.isEmpty()) {
            throw new EntityNotFoundException("Conversation not found: " + conversationId);
        }

        boolean isParticipant = messages.stream().anyMatch(
                m -> m.getSenderId().equals(currentUser.id()) || m.getRecipientId().equals(currentUser.id())
        );

        if (!isParticipant) {
            throw new ForbiddenException("Not authorized to view this conversation");
        }

        return toResponseList(messages);
    }

    public List<Recipient> getRecipients(CurrentUser currentUser) {
        if  (currentUser.role() != Role.PATIENT) {
            throw new ForbiddenException("Only patients can query available recipients");
        }

        return userRepository.findAllByRoleIn(List.of(Role.DOCTOR, Role.STAFF)).stream()
                .map(u -> new Recipient(u.getId(), u.getFirstName(), u.getLastName(), u.getRole()))
                .toList();
    }

    private List<MessageResponse> toResponseList(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }

        Set<UUID> userIds = messages.stream()
                .flatMap(m -> Stream.of(m.getSenderId(), m.getRecipientId()))
                .collect(Collectors.toSet());

        Map<UUID, String> namesById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> (u.getFirstName()+" "+u.getLastName()).trim()));

        return messages.stream()
                .map(m -> new MessageResponse(
                        m.getId(),
                        m.getConversationId(),
                        m.getSenderId(),
                        namesById.getOrDefault(m.getSenderId(), "Okänd"),
                        m.getRecipientId(),
                        namesById.getOrDefault(m.getRecipientId(), "Okänd"),
                        m.getSubject(),
                        m.getContent(),
                        m.getSentAt()
                )).toList();
    }
}
