package com.saeed.message.message.user;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class UserEventConsumer {
    private final MessageUserRepository messageUserRepository;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public UserEventConsumer(MessageUserRepository messageUserRepository, tools.jackson.databind.ObjectMapper objectMapper) {
        this.messageUserRepository = messageUserRepository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "user-synced", groupId = "message-service")
    public void onUserSynced(String payload) {
        MessageUser user = objectMapper.readValue(payload, MessageUser.class);
        messageUserRepository.save(user);
    }
}
