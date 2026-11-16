package com.saeed.backend.message;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    List<Message> findByRecipientIdOrderBySentAtDesc(UUID recipientId);
    List<Message> findBySenderIdOrderBySentAtDesc(UUID senderId);
    List<Message> findByConversationIdOrderBySentAtAsc(UUID conversationId);
}
