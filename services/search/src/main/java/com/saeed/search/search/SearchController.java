package com.saeed.search.search;

import com.saeed.search.common.exception.ForbiddenException;
import com.saeed.search.common.security.CurrentUser;
import com.saeed.search.common.security.Role;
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
            @RequestAttribute("currentUser") CurrentUser currentUser,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String condition
    ) {
        assertStaffOrDoctor(currentUser);
        return searchService.searchPatients(name, condition);
    }

    @GetMapping("/practitioners")
    public Flux<PractitionerSummaryDto> searchPractitioners(
            @RequestAttribute("currentUser") CurrentUser currentUser,
            @RequestParam(required = false) String name
    ) {
        assertStaffOrDoctor(currentUser);
        return searchService.searchPractitioners(name);
    }

    @GetMapping("/practitioners/{practitionerFhirId}/patients")
    public Flux<PatientSummaryDto> searchPractitionerPatients(
            @RequestAttribute("currentUser") CurrentUser currentUser,
            @PathVariable String practitionerFhirId
    ) {
        assertStaffOrDoctor(currentUser);
        return searchService.findPractitionerPatients(practitionerFhirId);
    }

    @GetMapping("/practitioners/{practitionerFhirId}/encounters")
    public Flux<EncounterSummaryDto> searchPractitionerEncounters(
            @RequestAttribute("currentUser") CurrentUser currentUser,
            @PathVariable String practitionerFhirId,
            @RequestParam(required = false) String date
    ) {
        assertStaffOrDoctor(currentUser);
        return searchService.findPractitionerEncounters(practitionerFhirId, date);
    }

    private void assertStaffOrDoctor(CurrentUser currentUser) {
        if (currentUser == null || (currentUser.role() != Role.STAFF && currentUser.role() != Role.DOCTOR)) {
            throw new ForbiddenException("Only clinical staff can search records");
        }
    }
}
