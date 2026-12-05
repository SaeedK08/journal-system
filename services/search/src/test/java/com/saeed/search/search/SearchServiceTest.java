package com.saeed.search.search;

import com.saeed.search.fhir.FhirJsonMapper;
import com.saeed.search.fhir.HapiFhirClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private HapiFhirClient fhirClient;

    private SearchService searchService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        searchService = new SearchService(fhirClient, new FhirJsonMapper());
    }

    @Test
    void searchPatients_byName_deduplicatesAcrossPages() {
        JsonNode page1 = json("""
                {
                  "resourceType": "Bundle",
                  "entry": [
                    { "resource": { "resourceType": "Patient", "id": "p-1", "name": [{ "use": "official", "given": ["Anna"], "family": "Berg" }] } }
                  ]
                }
                """);
        JsonNode page2 = json("""
                {
                  "resourceType": "Bundle",
                  "entry": [
                    { "resource": { "resourceType": "Patient", "id": "p-1", "name": [{ "use": "official", "given": ["Anna"], "family": "Berg" }] } },
                    { "resource": { "resourceType": "Patient", "id": "p-2", "name": [{ "use": "official", "given": ["Anna"], "family": "Lind" }] } }
                  ]
                }
                """);

        when(fhirClient.fetchBundles("/Patient", Map.of("name", "Anna")))
                .thenReturn(Flux.just(page1, page2));

        StepVerifier.create(searchService.searchPatients("Anna", null))
                .assertNext(p -> assertEquals("p-1", p.id()))
                .assertNext(p -> assertEquals("p-2", p.id()))
                .verifyComplete();
    }

    @Test
    void searchPatients_byNameAndCondition_intersectsResults() {
        JsonNode nameBundle = json("""
                {
                  "resourceType": "Bundle",
                  "entry": [
                    { "resource": { "resourceType": "Patient", "id": "p-1", "name": [{ "given": ["Anna"], "family": "Berg" }] } },
                    { "resource": { "resourceType": "Patient", "id": "p-2", "name": [{ "given": ["Anna"], "family": "Lind" }] } }
                  ]
                }
                """);
        JsonNode conditionBundle = json("""
                {
                  "resourceType": "Bundle",
                  "entry": [
                    { "resource": { "resourceType": "Condition", "id": "c-1" } },
                    { "resource": { "resourceType": "Patient", "id": "p-2", "name": [{ "given": ["Anna"], "family": "Lind" }] } }
                  ]
                }
                """);

        when(fhirClient.fetchBundles("/Patient", Map.of("name", "Anna")))
                .thenReturn(Flux.just(nameBundle));
        when(fhirClient.fetchBundles("/Condition", Map.of("code:text", "Hypertension", "_include", "Condition:subject")))
                .thenReturn(Flux.just(conditionBundle));

        StepVerifier.create(searchService.searchPatients("Anna", "Hypertension"))
                .assertNext(p -> assertEquals("p-2", p.id()))
                .verifyComplete();
    }

    @Test
    void searchPatients_missingParams_emitsIllegalArgumentException() {
        StepVerifier.create(searchService.searchPatients("   ", null))
                .expectError(IllegalArgumentException.class)
                .verify();
    }

    @Test
    void findPractitionerPatients_extractsOnlyIncludedPatients() {
        JsonNode mixedBundle = json("""
                {
                  "resourceType": "Bundle",
                  "entry": [
                    { "resource": { "resourceType": "Encounter", "id": "enc-1" } },
                    { "resource": { "resourceType": "Patient", "id": "p-9", "name": [{ "given": ["Stina"], "family": "Gustafsson" }] } }
                  ]
                }
                """);

        when(fhirClient.fetchBundles("/Encounter", Map.of("participant", "Practitioner/doc-1", "_include", "Encounter:subject")))
                .thenReturn(Flux.just(mixedBundle));

        StepVerifier.create(searchService.findPractitionerPatients("doc-1"))
                .assertNext(p -> {
                    assertEquals("p-9", p.id());
                    assertEquals("Stina", p.firstName());
                    assertEquals("Gustafsson", p.lastName());
                })
                .verifyComplete();
    }

    @Test
    void findPractitionerEncounters_invalidDate_emitsIllegalArgumentException() {
        StepVerifier.create(searchService.findPractitionerEncounters("doc-1", "not-a-date"))
                .expectError(IllegalArgumentException.class)
                .verify();
    }

    private JsonNode json(String raw) {
        return objectMapper.readTree(raw);
    }
}
