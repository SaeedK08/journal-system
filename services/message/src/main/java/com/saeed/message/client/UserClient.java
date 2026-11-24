package com.saeed.message.client;

import com.saeed.message.client.dto.UserDto;
import com.saeed.message.common.security.CurrentUser;
import com.saeed.message.message.dto.Recipient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class UserClient {
    private final RestClient restClient;

    public UserClient(@Value("${user-service.url}") String userServiceUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(userServiceUrl)
                .build();
    }

    public Optional<UserDto> getUserById(UUID userId, CurrentUser currentUser) {
        try {
            UserDto user = restClient.get()
                    .uri("/api/users/{id}", userId)
                    .header("X-User-Id", currentUser.id().toString())
                    .header("X-User-Role", currentUser.role().name())
                    .header("X-User-FhirId", currentUser.fhirId())
                    .header("X-User-Name", currentUser.fullName())
                    .retrieve()
                    .body(UserDto.class);
            return Optional.ofNullable(user);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    public List<Recipient> getRecipients(CurrentUser currentUser) {
        Recipient[] recipients = restClient.get()
                .uri("/api/users/recipients")
                .header("X-User-Id", currentUser.id().toString())
                .header("X-User-Role", currentUser.role().name())
                .header("X-User-FhirId", currentUser.fhirId())
                .header("X-User-Name", currentUser.fullName())
                .retrieve()
                .body(Recipient[].class);
        return recipients != null ? List.of(recipients) : List.of();
    }
}
