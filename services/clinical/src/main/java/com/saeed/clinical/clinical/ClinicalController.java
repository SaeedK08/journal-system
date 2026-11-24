package com.saeed.clinical.clinical;
import com.saeed.clinical.clinical.dto.*;
import com.saeed.clinical.common.exception.ForbiddenException;
import com.saeed.clinical.common.security.CurrentUser;
import com.saeed.clinical.common.security.Role;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Optional;

@RestController
@RequestMapping("/api/clinical")
public class ClinicalController {
    private final ClinicalService clinicalService;

    public ClinicalController(ClinicalService clinicalService) {
        this.clinicalService = clinicalService;
    }

    @GetMapping("/lookup")
    public ResponseEntity<ClinicalIdentity> lookup(@RequestParam String identifier) {
        ClinicalIdentity identity = clinicalService.lookupByIdentifier(identifier)
                .orElseThrow(() -> new EntityNotFoundException("No patient or practitioner found for identifier: " +
                        identifier));
        return ResponseEntity.ok(identity);
    }

    @GetMapping("/patients/{patientFhirId}")
    public ResponseEntity<PatientDetailsDto> getDetails(
            @PathVariable String patientFhirId,
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        assertCanAccessPatient(currentUser, patientFhirId);
        PatientDetailsDto patient = clinicalService.getPatientDetails(patientFhirId)
                .orElseThrow(() -> new EntityNotFoundException("No patient found for current user"));
        return ResponseEntity.ok(patient);
    }

    @GetMapping("/patients/{patientFhirId}/journal")
    public ResponseEntity<PatientJournalDto> getJournal(
            @PathVariable String patientFhirId,
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        assertCanAccessPatient(currentUser, patientFhirId);
        return ResponseEntity.ok(clinicalService.getPatientJournal(patientFhirId));
    }

    @PostMapping("/patients/{patientFhirId}/conditions")
    public ResponseEntity<ConditionDto> createCondition(
        @PathVariable String patientFhirId,
        @RequestBody CreateConditionRequest request,
        @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        assertCanWrite(currentUser);
        ConditionDto condition = clinicalService.createCondition(patientFhirId, request,  currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(condition);
    }

    @PostMapping("patients/{patientFhirId}/notes")
    public ResponseEntity<ObservationDto> createObservation(
            @PathVariable String patientFhirId,
            @RequestBody CreateNoteRequest request,
            @RequestAttribute("currentUser") CurrentUser currentUser
    ) {
        assertCanWrite(currentUser);
        ObservationDto observation = clinicalService.createNote(patientFhirId, request,  currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(observation);
    }

    private void assertCanAccessPatient(CurrentUser currentUser, String patientFhirId) {
        if (currentUser.role() == Role.PATIENT && !currentUser.fhirId().equals(patientFhirId)) {
            throw new ForbiddenException("Not authorized to access other patients' records ");
        }
    }

    private void assertCanWrite(CurrentUser currentUser) {
        if (currentUser.role() != Role.DOCTOR && currentUser.role() != Role.STAFF) {
            throw new ForbiddenException("Only clinical staff can create notes and diagnoses");
        }
    }
}
