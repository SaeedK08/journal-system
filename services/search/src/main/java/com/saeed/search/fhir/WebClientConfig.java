package com.saeed.search.fhir;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {
    @Bean
    public WebClient hapiWebClient(
            @Value("${hapi.base-url}") String baseUrl,
            WebClient.Builder builder) {
        int maxBufferSize = 1024 * 1024 * 4;        // 4 MB
        return builder.baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, "application/json, application/fhir+json")
                .codecs(codecs -> codecs
                        .defaultCodecs()
                        .maxInMemorySize(maxBufferSize))
                .build();
    }
}
