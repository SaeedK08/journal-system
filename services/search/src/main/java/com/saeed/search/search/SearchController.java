package com.saeed.search.search;

import com.saeed.search.dto.EncounterSummaryDto;
import com.saeed.search.dto.PatientSummaryDto;
import com.saeed.search.dto.PractitionerSummaryDto;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/search")
public class SearchController {
    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/patients")
    public Flux<PatientSummaryDto> searchPatients(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String condition
    ) {
        return searchService.searchPatients(name, condition);
    }

    @GetMapping("/practitioners")
    public Flux<PractitionerSummaryDto> searchPractitioners(
            @RequestParam(required = false) String name
    ) {
        return searchService.searchPractitioners(name);
    }

    @GetMapping("/practitioners/{practitionerFhirId}/patients")
    public Flux<PatientSummaryDto> searchPractitionerPatients(
            @PathVariable String practitionerFhirId
    ) {
        return searchService.findPractitionerPatients(practitionerFhirId);
    }

    @GetMapping("/practitioners/{practitionerFhirId}/encounters")
    public Flux<EncounterSummaryDto> searchPractitionerEncounters(
            @PathVariable String practitionerFhirId,
            @RequestParam(required = false) String date
    ) {
        return searchService.findPractitionerEncounters(practitionerFhirId, date);
    }
}
