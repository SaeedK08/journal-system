package com.saeed.user.user.event;

import com.saeed.user.user.dto.UserResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class UserEventPublisher {
    public static final String USER_SYNCED_TOPIC = "user-synced";
    private static final Logger log = LoggerFactory.getLogger(UserEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public UserEventPublisher(KafkaTemplate<String, String> kafkaTemplate,  tools.jackson.databind.ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishUserSynced(UserResponse event) {
        String jsonEvent = objectMapper.writeValueAsString(event);
        kafkaTemplate.send(USER_SYNCED_TOPIC, event.id().toString(), jsonEvent)
                .whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.error(ex.getMessage(), ex);
                    }
                });

    }
}
