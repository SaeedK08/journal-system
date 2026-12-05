package com.saeed.search.fhir;

import com.saeed.search.common.exception.UpstreamServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.util.Map;

@Component
public class HapiFhirClient {
    private final WebClient webClient;
    private final int pageSize;
    private final int maxPages;
    private final String baseUrl;

    public HapiFhirClient(WebClient webClient,
                          @Value("${hapi.page-size}")int pageSize,
                          @Value("${hapi.max-pages}")int maxPages,
                          @Value("${hapi.base-url}") String baseUrl) {
        this.webClient = webClient;
        this.pageSize = pageSize;
        this.maxPages = maxPages;
        this.baseUrl = baseUrl;
    }

    public Flux<JsonNode> fetchBundles(String resourcePath, Map<String, String> queryParams) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl)
                .path(resourcePath)
                .queryParam("_count", pageSize);
        if (queryParams != null && !queryParams.isEmpty()) {
            queryParams.forEach(builder::queryParam);
        }
        URI uri = builder.build().encode().toUri();
        return fetchPage(uri)
                .expand(bundle -> {
                    String nextUrl = extractNextLink(bundle);
                    return nextUrl != null ? fetchPage(URI.create(nextUrl)) : Mono.empty();
                })
                .take(maxPages);
    }

    private Mono<JsonNode> fetchPage(URI uri) {
        return webClient.get()
                .uri(uri)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .onErrorMap(
                        WebClientResponseException.class,
                        ex -> new UpstreamServiceException("HAPI FHIR returned " + ex.getStatusCode())
                )
                .onErrorMap(
                        WebClientRequestException.class,
                        ex -> new UpstreamServiceException("Could not reach HAPI FHIR server")
                );
    }
    private String extractNextLink(JsonNode bundle) {
        JsonNode links = bundle.path("link");
        if (!links.isArray())   return null;
        for  (JsonNode link : links) {
            if ("next".equals(link.path("relation").asString(""))) {
                String nextLink = link.path("url").asString("");
                return nextLink.isBlank() ? null : nextLink;
            }
        }
        return null;
    }
}
