package com.saeed.user.user.event;

import com.saeed.user.common.security.Role;
import com.saeed.user.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserEventPublisherTest {

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private UserEventPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new UserEventPublisher(kafkaTemplate, new ObjectMapper());
    }

    @Test
    void publishUserSynced_shouldSendSerializedJsonWithUserIdAsKey() {
        UUID userId = UUID.randomUUID();
        UserResponse event = new UserResponse(userId, "Viktor", "Bergman", Role.DOCTOR);
        when(kafkaTemplate.send(eq(UserEventPublisher.USER_SYNCED_TOPIC), eq(userId.toString()), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishUserSynced(event);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(
                eq(UserEventPublisher.USER_SYNCED_TOPIC),
                eq(userId.toString()),
                payloadCaptor.capture()
        );

        String json = payloadCaptor.getValue();
        assertTrue(json.contains(userId.toString()));
        assertTrue(json.contains("\"firstName\":\"Viktor\""));
        assertTrue(json.contains("\"lastName\":\"Bergman\""));
        assertTrue(json.contains("\"role\":\"DOCTOR\""));
    }
}
