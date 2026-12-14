package com.saeed.message.message;

import com.saeed.message.common.exception.ForbiddenException;
import com.saeed.message.common.security.CurrentUser;
import com.saeed.message.common.security.Role;
import com.saeed.message.message.dto.MessageResponse;
import com.saeed.message.message.dto.Recipient;
import com.saeed.message.message.dto.ReplyRequest;
import com.saeed.message.message.dto.SendMessageRequest;
import com.saeed.message.message.user.MessageUser;
import com.saeed.message.message.user.MessageUserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class MessageService {
    private final MessageRepository messageRepository;
    private final MessageUserRepository messageUserRepository;

    public MessageService(MessageRepository messageRepository, MessageUserRepository messageUserRepository) {
        this.messageRepository = messageRepository;
        this.messageUserRepository = messageUserRepository;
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

        // Fetch recipient from message-users table to verify their existence and role
        MessageUser recipient = messageUserRepository.findById(request.recipientId())
                .orElseThrow(() -> new EntityNotFoundException("Recipient not found: " + request.recipientId()));

        if (recipient.getRole() != Role.DOCTOR && recipient.getRole() != Role.STAFF) {
            throw new ForbiddenException("Patients can only message clinical staff");
        }

        String senderName = currentUser.fullName();
        String recipientName = (recipient.getFirstName() + " " + recipient.getLastName()).trim();

        Message message = new Message(
                UUID.randomUUID(),
                currentUser.id(),
                senderName,
                request.recipientId(),
                recipientName,
                request.subject(),
                request.content()
        );

        return toResponse(messageRepository.save(message));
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

        boolean isOriginalSender = original.getSenderId().equals(currentUser.id());
        UUID recipientId = isOriginalSender ? original.getRecipientId() : original.getSenderId();
        String recipientName = isOriginalSender ? original.getRecipientName() : original.getSenderName();
        String senderName = currentUser.fullName();

        String subject = original.getSubject().startsWith("Sv: ")
                ? original.getSubject()
                : "Sv: " + original.getSubject();

        Message reply = new Message(
                original.getConversationId(),
                currentUser.id(),
                senderName,
                recipientId,
                recipientName,
                subject,
                request.content()
        );

        return toResponse(messageRepository.save(reply));
    }

    public List<MessageResponse> getInbox(UUID recipientId) {
        return toResponseList(messageRepository.findByRecipientIdOrderBySentAtDesc(recipientId));
    }

    public List<MessageResponse> getSent(UUID senderId) {
        return toResponseList(messageRepository.findBySenderIdOrderBySentAtDesc(senderId));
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
        if (currentUser == null || currentUser.role() != Role.PATIENT) {
            throw new ForbiddenException("Only patients can query available recipients");
        }

        return messageUserRepository.findAllByRoleIn(List.of(Role.DOCTOR,  Role.STAFF)).stream()
                .map(user -> new Recipient(
                        user.getId(),
                        user.getFirstName(),
                        user.getLastName(),
                        user.getRole()
                ))
                .toList();
    }

    private MessageResponse toResponse(Message message) {
        return new MessageResponse(
                message.getId(),
                message.getConversationId(),
                message.getSenderId(),
                message.getSenderName(),
                message.getRecipientId(),
                message.getRecipientName(),
                message.getSubject(),
                message.getContent(),
                message.getSentAt()
        );
    }

    private List<MessageResponse> toResponseList(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        return messages.stream().map(this::toResponse).toList();
    }
}
