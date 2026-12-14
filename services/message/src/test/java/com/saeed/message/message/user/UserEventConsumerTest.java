package com.saeed.message.message.user;

import com.saeed.message.common.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserEventConsumerTest {

    @Mock
    private MessageUserRepository messageUserRepository;

    private UserEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new UserEventConsumer(messageUserRepository, new ObjectMapper());
    }

    @Test
    void onUserSynced_shouldDeserializeJsonAndSaveMessageUser() {
        UUID userId = UUID.randomUUID();
        String payload = """
                {"id":"%s","firstName":"Viktor","lastName":"Bergman","role":"DOCTOR"}
                """.formatted(userId);

        consumer.onUserSynced(payload);

        ArgumentCaptor<MessageUser> captor = ArgumentCaptor.forClass(MessageUser.class);
        verify(messageUserRepository).save(captor.capture());

        MessageUser saved = captor.getValue();
        assertEquals(userId, saved.getId());
        assertEquals("Viktor", saved.getFirstName());
        assertEquals("Bergman", saved.getLastName());
        assertEquals(Role.DOCTOR, saved.getRole());
    }
}
