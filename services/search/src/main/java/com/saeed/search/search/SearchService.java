package com.saeed.search.search;
import com.saeed.search.dto.EncounterSummaryDto;
import com.saeed.search.dto.PatientSummaryDto;
import com.saeed.search.dto.PractitionerSummaryDto;
import com.saeed.search.fhir.FhirJsonMapper;
import com.saeed.search.fhir.HapiFhirClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SearchService {
    private final HapiFhirClient fhirClient;
    private final FhirJsonMapper mapper;
    public SearchService(HapiFhirClient fhirClient, FhirJsonMapper mapper) {
        this.fhirClient = fhirClient;
        this.mapper = mapper;
    }

    public Flux<PatientSummaryDto> searchPatients(String name, String condition) {
        if (!hasText(name) && !hasText(condition)) {
            return Flux.error(new IllegalArgumentException("At least one of 'name' or 'condition' must be provided"));
        }
        if (hasText(name) && hasText(condition)) {
            return Mono.zip(
                    searchPatientsByName(name.trim()).collectList(),
                    searchPatientsByCondition(condition.trim()).collectList()
            ).flatMapIterable(tuple -> {
                Set<String> conditionPatientIds = tuple.getT2().stream()
                        .map(PatientSummaryDto::id)
                        .collect(Collectors.toSet());
                return tuple.getT1().stream()
                        .filter(patient -> conditionPatientIds.contains(patient.id()))
                        .toList();
            });
        }
        if (hasText(name)) {
            return searchPatientsByName(name.trim());
        }
        return searchPatientsByCondition(condition.trim());
    }

    public Flux<PractitionerSummaryDto> searchPractitioners(String name) {
        if (!hasText(name)) {
            return Flux.error(new IllegalArgumentException("Search 'name' must be provided"));
        }

        return fhirClient.fetchBundles("/Practitioner", Map.of("name", name))
                .flatMapIterable(bundle -> mapper.extractResources(bundle, "Practitioner"))
                .map(mapper::toPractitionerSummary)
                .distinct(PractitionerSummaryDto::id);
    }

    public Flux<PatientSummaryDto> findPractitionerPatients(String practitionerFhirId) {
        if (!hasText(practitionerFhirId)) {
            return Flux.error(new IllegalArgumentException("practitionerFhirId is required"));
        }
        return fhirClient.fetchBundles("/Encounter",
                Map.of("participant", "Practitioner/" + practitionerFhirId.trim(), "_include", "Encounter:subject"))
                .flatMapIterable(bundle -> mapper.extractResources(bundle, "Patient"))
                .map(mapper::toPatientSummary)
                .distinct(PatientSummaryDto::id);
    }

    public Flux<EncounterSummaryDto> findPractitionerEncounters(String practitionerFhirId, String date) {
        if (!hasText(practitionerFhirId)) {
            return Flux.error(new IllegalArgumentException("practitionerFhirId is required"));
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("participant", "Practitioner/" + practitionerFhirId.trim());
        if (hasText(date)) {
            try {
                LocalDate.parse(date.trim());
                params.put("date", date.trim());
            } catch (DateTimeParseException ex) {
                return Flux.error(new IllegalArgumentException("Invalid date format, expected YYYY-MM-DD"));
            }
        }
        return fhirClient.fetchBundles("/Encounter", params)
                .flatMapIterable(bundle -> mapper.extractResources(bundle, "Encounter"))
                .map(mapper::toEncounterSummary)
                .distinct(EncounterSummaryDto::id);
    }

    private Flux<PatientSummaryDto> searchPatientsByName(String name) {
        return fhirClient.fetchBundles("/Patient", Map.of("name", name))
                .flatMapIterable(bundle -> mapper.extractResources(bundle, "Patient"))
                .map(mapper::toPatientSummary)
                .distinct(PatientSummaryDto::id);
    }

    private Flux<PatientSummaryDto> searchPatientsByCondition(String condition) {
        return fhirClient.fetchBundles("/Condition", Map.of("code:text", condition, "_include", "Condition:subject"))
                .flatMapIterable(bundle -> mapper.extractResources(bundle, "Patient"))
                .map(mapper::toPatientSummary)
                .distinct(PatientSummaryDto::id);
    }

    private boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}
