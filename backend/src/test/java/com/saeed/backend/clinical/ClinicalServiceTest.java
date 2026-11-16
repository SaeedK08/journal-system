package com.saeed.backend.clinical;

import ca.uhn.fhir.rest.api.MethodOutcome;
import ca.uhn.fhir.rest.client.api.IGenericClient;
import ca.uhn.fhir.rest.gclient.ICreate;
import ca.uhn.fhir.rest.gclient.ICreateTyped;
import ca.uhn.fhir.rest.gclient.ICriterion;
import ca.uhn.fhir.rest.server.exceptions.ResourceNotFoundException;
import com.saeed.backend.auth.User;
import com.saeed.backend.auth.UserRepository;
import com.saeed.backend.clinical.dto.*;
import com.saeed.backend.common.security.CurrentUser;
import com.saeed.backend.common.security.Role;
import jakarta.persistence.EntityNotFoundException;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.hl7.fhir.r4.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClinicalServiceTest {

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private IGenericClient fhirClient;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ClinicalService clinicalService;

    private UUID doctorUserId;
    private CurrentUser doctorCurrentUser;
    private User doctorDbUser;
    private String patientFhirId;

    @BeforeEach
    void setUp() {
        doctorUserId = UUID.randomUUID();
        doctorCurrentUser = new CurrentUser(doctorUserId, Role.DOCTOR, "doc-fhir-42");

        doctorDbUser = new User("Viktor", "Bergman", Role.DOCTOR, "viktor@kth.se", "hash", "doc-fhir-42");
        doctorDbUser.setId(doctorUserId);

        patientFhirId = "patient-fhir-99";
    }

    // =========================================================================
    // 1. Tests for lookupByIdentifier() & Edge Cases
    // =========================================================================

    @Test
    void lookupByIdentifier_whenIdentifierIsBlankOrNull_shouldReturnEmpty() {
        assertTrue(clinicalService.lookupByIdentifier(null).isEmpty());
        assertTrue(clinicalService.lookupByIdentifier("").isEmpty());
        assertTrue(clinicalService.lookupByIdentifier("   ").isEmpty());
        verifyNoInteractions(fhirClient);
    }

    @Test
    void lookupByIdentifier_whenPatientFound_shouldReturnPatientIdentity() {
        Patient patient = new Patient();
        patient.setId("pat-100");
        patient.addName().setFamily("Gustafsson").addGiven("Emma");

        Bundle bundle = new Bundle();
        bundle.addEntry().setResource(patient);

        when(fhirClient.search()
                .forResource(Patient.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(bundle);

        Optional<ClinicalIdentity> identity = clinicalService.lookupByIdentifier("19900101-1234");

        assertTrue(identity.isPresent());
        assertEquals("pat-100", identity.get().fhirId());
        assertEquals("Emma", identity.get().firstName());
        assertEquals("Gustafsson", identity.get().lastName());
        assertEquals(Role.PATIENT, identity.get().role());
    }

    @Test
    void lookupByIdentifier_whenPractitionerWithDoctorTagFound_shouldReturnDoctorIdentity() {
        // Patient search returns empty bundle
        Bundle emptyPatientBundle = new Bundle();
        when(fhirClient.search()
                .forResource(Patient.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(emptyPatientBundle);

        // Practitioner with tag "doctor"
        Practitioner practitioner = new Practitioner();
        practitioner.setId("prac-200");
        practitioner.addName().setFamily("Bergman").addGiven("Viktor");
        practitioner.getMeta().addTag("https://kth.se", "doctor", "Doctor");

        Bundle practitionerBundle = new Bundle();
        practitionerBundle.addEntry().setResource(practitioner);

        when(fhirClient.search()
                .forResource(Practitioner.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(practitionerBundle);

        Optional<ClinicalIdentity> identity = clinicalService.lookupByIdentifier("DOC-001");

        assertTrue(identity.isPresent());
        assertEquals("prac-200", identity.get().fhirId());
        assertEquals("Viktor", identity.get().firstName());
        assertEquals("Bergman", identity.get().lastName());
        assertEquals(Role.DOCTOR, identity.get().role());
    }

    @Test
    void lookupByIdentifier_whenPractitionerWithoutDoctorTagFound_shouldReturnStaffIdentity() {
        Bundle emptyPatientBundle = new Bundle();
        when(fhirClient.search()
                .forResource(Patient.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(emptyPatientBundle);

        // Practitioner without doctor tag -> Staff (nurse, receptionist, etc.)
        Practitioner staff = new Practitioner();
        staff.setId("prac-300");
        staff.addName().setFamily("Sköterska").addGiven("Anna");

        Bundle practitionerBundle = new Bundle();
        practitionerBundle.addEntry().setResource(staff);

        when(fhirClient.search()
                .forResource(Practitioner.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(practitionerBundle);

        Optional<ClinicalIdentity> identity = clinicalService.lookupByIdentifier("NURSE-002");

        assertTrue(identity.isPresent());
        assertEquals("prac-300", identity.get().fhirId());
        assertEquals("Anna", identity.get().firstName());
        assertEquals("Sköterska", identity.get().lastName());
        assertEquals(Role.STAFF, identity.get().role());
    }

    @Test
    void lookupByIdentifier_whenNeitherPatientNorPractitionerFound_shouldReturnEmpty() {
        Bundle emptyBundle = new Bundle();
        when(fhirClient.search()
                .forResource(Patient.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(emptyBundle);

        when(fhirClient.search()
                .forResource(Practitioner.class)
                .where(any(ICriterion.class))
                .returnBundle(Bundle.class)
                .execute()).thenReturn(emptyBundle);

        Optional<ClinicalIdentity> identity = clinicalService.lookupByIdentifier("UNKNOWN-ID");
        assertTrue(identity.isEmpty());
    }

    // =========================================================================
    // 2. Tests for getPatientDetails() & Edge Cases
    // =========================================================================

    @Test
    void getPatientDetails_whenIdIsBlankOrNull_shouldReturnEmpty() {
        assertTrue(clinicalService.getPatientDetails(null).isEmpty());
        assertTrue(clinicalService.getPatientDetails("   ").isEmpty());
        verifyNoInteractions(fhirClient);
    }

    @Test
    void getPatientDetails_whenPatientNotFoundInFhir_shouldReturnEmpty() {
        when(fhirClient.read().resource(Patient.class).withId("unknown-patient").execute())
                .thenThrow(new ResourceNotFoundException("Not found"));

        Optional<PatientDetailsDto> details = clinicalService.getPatientDetails("unknown-patient");
        assertTrue(details.isEmpty());
    }

    @Test
    void getPatientDetails_whenPatientHasCompleteDemographics_shouldMapAllFields() {
        Patient patient = new Patient();
        patient.setId("pat-detail-1");
        patient.addName().setFamily("Andersson").addGiven("Erik");
        patient.setGender(Enumerations.AdministrativeGender.MALE);
        patient.setBirthDate(new Date(946684800000L)); // 2000-01-01

        patient.addIdentifier()
                .setSystem("http://electronichealth.se/identifier/personnummer")
                .setValue("20000101-1234");

        patient.addTelecom()
                .setSystem(ContactPoint.ContactPointSystem.PHONE)
                .setValue("0701122334");

        Address address = patient.addAddress();
        address.addLine("Kungsgatan 12");
        address.setPostalCode("11122");
        address.setCity("Stockholm");

        patient.getMaritalStatus().setText("Gift");
        patient.addCommunication().getLanguage().setText("Svenska");

        when(fhirClient.read().resource(Patient.class).withId("pat-detail-1").execute())
                .thenReturn(patient);

        Optional<PatientDetailsDto> result = clinicalService.getPatientDetails("pat-detail-1");

        assertTrue(result.isPresent());
        PatientDetailsDto dto = result.get();
        assertEquals("pat-detail-1", dto.id());
        assertEquals("Erik", dto.firstName());
        assertEquals("Andersson", dto.lastName());
        assertEquals("20000101-1234", dto.personnummer());
        assertEquals("male", dto.gender());
        assertEquals("0701122334", dto.phone());
        assertEquals("Kungsgatan 12, 11122, Stockholm", dto.address());
        assertEquals("Gift", dto.maritalStatus());
        assertEquals("Svenska", dto.language());
    }

    @Test
    void getPatientDetails_whenPatientHasMinimalDemographics_shouldHandleNullsSafely() {
        Patient patient = new Patient();
        patient.setId("pat-sparse");
        // No name, no identifier, no telecom, no address, no marital status, no communication

        when(fhirClient.read().resource(Patient.class).withId("pat-sparse").execute())
                .thenReturn(patient);

        Optional<PatientDetailsDto> result = clinicalService.getPatientDetails("pat-sparse");

        assertTrue(result.isPresent());
        PatientDetailsDto dto = result.get();
        assertEquals("pat-sparse", dto.id());
        assertEquals("", dto.firstName());
        assertEquals("", dto.lastName());
        assertEquals("", dto.personnummer());
        assertEquals("", dto.gender());
        assertEquals("", dto.phone());
        assertEquals("", dto.address());
        assertEquals("", dto.maritalStatus());
        assertEquals("", dto.language());
    }

    // =========================================================================
    // 3. Tests for getPatientJournal() & Observation Types
    // =========================================================================

    @Test
    void getPatientJournal_whenPatientIdIsBlank_shouldReturnEmptyDto() {
        PatientJournalDto journal = clinicalService.getPatientJournal(null);
        assertNotNull(journal);
        assertTrue(journal.conditions().isEmpty());
        assertTrue(journal.encounters().isEmpty());
        assertTrue(journal.observations().isEmpty());

        PatientJournalDto journal2 = clinicalService.getPatientJournal("   ");
        assertTrue(journal2.conditions().isEmpty());
        verifyNoInteractions(fhirClient);
    }

    @Test
    void getPatientJournal_whenPatientHasConditions_shouldMapConditionsCorrectly() {
        // Condition with text, note, onset date, and recorder
        Condition condition = new Condition();
        condition.setId("cond-1");
        condition.setCode(new CodeableConcept().setText("Astma"));
        condition.setClinicalStatus(new CodeableConcept().addCoding(
                new Coding("http://terminology.hl7.org/CodeSystem/condition-clinical", "active", "Active")));
        condition.setOnset(new DateTimeType("2023-04-12"));
        condition.addNote(new Annotation().setText("Inhalation vid behov"));
        Reference recorder = new Reference("Practitioner/doc-99");
        recorder.setDisplay("Dr Hansson");
        condition.setRecorder(recorder);

        Bundle conditionBundle = new Bundle();
        conditionBundle.addEntry().setResource(condition);

        when(fhirClient.search()
                .forResource(Condition.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(conditionBundle);

        when(fhirClient.search()
                .forResource(Encounter.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(new Bundle());

        when(fhirClient.search()
                .forResource(Observation.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(new Bundle());

        PatientJournalDto journal = clinicalService.getPatientJournal("patient-fhir-99");

        assertEquals(1, journal.conditions().size());
        ConditionDto dto = journal.conditions().getFirst();
        assertEquals("cond-1", dto.id());
        assertEquals("Astma", dto.display());
        assertEquals("active", dto.clinicalStatus());
        assertEquals("2023-04-12", dto.date());
        assertEquals("Inhalation vid behov", dto.note());
        assertEquals("doc-99", dto.authorId());
        assertEquals("Dr Hansson", dto.authorName());
    }

    @Test
    void getPatientJournal_whenPatientHasEncounters_shouldMapEncountersCorrectly() {
        Encounter encounter = new Encounter();
        encounter.setId("enc-1");
        encounter.addType().setText("Akutbesök");
        encounter.setClass_(new Coding("http://terminology.hl7.org/CodeSystem/v3-ActCode", "EMER", "emergency"));
        encounter.addReasonCode().setText("Bröstsmärta");
        encounter.getPeriod().setStart(new Date());
        encounter.addParticipant().getIndividual().setReference("Practitioner/doc-88").setDisplay("Dr Bergman");
        encounter.getSubject().setReference("Patient/pat-99").setDisplay("Emma Gustafsson");
        encounter.getServiceProvider().setDisplay("Södersjukhuset");

        Bundle encounterBundle = new Bundle();
        encounterBundle.addEntry().setResource(encounter);

        when(fhirClient.search()
                .forResource(Condition.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(new Bundle());

        when(fhirClient.search()
                .forResource(Encounter.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(encounterBundle);

        when(fhirClient.search()
                .forResource(Observation.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(new Bundle());

        PatientJournalDto journal = clinicalService.getPatientJournal("patient-fhir-99");

        assertEquals(1, journal.encounters().size());
        EncounterDto dto = journal.encounters().getFirst();
        assertEquals("enc-1", dto.id());
        assertEquals("Akutbesök", dto.type());
        assertEquals("EMER", dto.classCode());
        assertEquals("Bröstsmärta", dto.reason());
        assertEquals("doc-88", dto.practitionerId());
        assertEquals("Dr Bergman", dto.practitionerName());
        assertEquals("pat-99", dto.patientId());
        assertEquals("Emma Gustafsson", dto.patientName());
        assertEquals("Södersjukhuset", dto.organizationName());
    }

    @Test
    void getPatientJournal_whenPatientHasQuantityAndComponentObservations_shouldFormatValuesCorrectly() {
        // 1. Quantity Observation (e.g., Body Weight: 72.5 kg)
        Observation weightObs = new Observation();
        weightObs.setId("obs-wt");
        weightObs.setCode(new CodeableConcept().setText("Kroppsvikt"));
        weightObs.setValue(new Quantity().setValue(72.5).setUnit("kg"));

        // 2. Component Observation (e.g., Blood Pressure: Systolic and Diastolic)
        Observation bpObs = new Observation();
        bpObs.setId("obs-bp");
        bpObs.setCode(new CodeableConcept().setText("Blodtryck"));
        Observation.ObservationComponentComponent systolic = bpObs.addComponent();
        systolic.setCode(new CodeableConcept().setText("Systoliskt"));
        systolic.setValue(new Quantity().setValue(120).setUnit("mmHg"));
        Observation.ObservationComponentComponent diastolic = bpObs.addComponent();
        diastolic.setCode(new CodeableConcept().setText("Diastoliskt"));
        diastolic.setValue(new Quantity().setValue(80).setUnit("mmHg"));

        // 3. String Observation (e.g. Free-text note)
        Observation textObs = new Observation();
        textObs.setId("obs-txt");
        textObs.setCode(new CodeableConcept().setText("Anteckning"));
        textObs.setValue(new StringType("Patienten mår bra"));

        // 4. Coded Observation (e.g. Smoking status)
        Observation codedObs = new Observation();
        codedObs.setId("obs-code");
        codedObs.setCode(new CodeableConcept().setText("Tobaksvanor"));
        codedObs.setValue(new CodeableConcept().setText("Icke-rökare"));

        Bundle obsBundle = new Bundle();
        obsBundle.addEntry().setResource(weightObs);
        obsBundle.addEntry().setResource(bpObs);
        obsBundle.addEntry().setResource(textObs);
        obsBundle.addEntry().setResource(codedObs);

        when(fhirClient.search()
                .forResource(Condition.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(new Bundle());

        when(fhirClient.search()
                .forResource(Encounter.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(new Bundle());

        when(fhirClient.search()
                .forResource(Observation.class)
                .where(any(ICriterion.class))
                .count(100)
                .returnBundle(Bundle.class)
                .execute()).thenReturn(obsBundle);

        PatientJournalDto journal = clinicalService.getPatientJournal("patient-fhir-99");

        assertEquals(4, journal.observations().size());
        assertEquals("72.5 kg", journal.observations().get(0).value());
        assertEquals("Systoliskt: 120 mmHg, Diastoliskt: 80 mmHg", journal.observations().get(1).value());
        assertEquals("Patienten mår bra", journal.observations().get(2).value());
        assertEquals("Icke-rökare", journal.observations().get(3).value());
    }

    // =========================================================================
    // 4. Tests for createCondition() & Validation Edge Cases
    // =========================================================================

    @Test
    void createCondition_whenDiagnosisIsBlankOrNull_shouldThrowIllegalArgumentException() {
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class, () ->
                clinicalService.createCondition(patientFhirId, null, doctorCurrentUser));
        assertEquals("Diagnosis cannot be blank", ex1.getMessage());

        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class, () ->
                clinicalService.createCondition(patientFhirId, new CreateConditionRequest(null, "note"), doctorCurrentUser));
        assertEquals("Diagnosis cannot be blank", ex2.getMessage());

        IllegalArgumentException ex3 = assertThrows(IllegalArgumentException.class, () ->
                clinicalService.createCondition(patientFhirId, new CreateConditionRequest("   ", "note"), doctorCurrentUser));
        assertEquals("Diagnosis cannot be blank", ex3.getMessage());

        verifyNoInteractions(fhirClient);
    }

    @Test
    void createCondition_whenPatientDoesNotExist_shouldThrowEntityNotFoundException() {
        CreateConditionRequest request = new CreateConditionRequest("Diabetes typ 2", "Kontroll");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenThrow(new ResourceNotFoundException("Patient not found"));

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                clinicalService.createCondition(patientFhirId, request, doctorCurrentUser));

        assertTrue(ex.getMessage().contains("Patient not found: " + patientFhirId));
        verify(fhirClient.create(), never()).resource(any(IBaseResource.class));
    }

    @Test
    void createCondition_whenAuthorNotFoundInDb_shouldThrowEntityNotFoundException() {
        CreateConditionRequest request = new CreateConditionRequest("Diabetes typ 2", "Kontroll");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenReturn(new Patient());
        when(userRepository.findById(doctorUserId)).thenReturn(Optional.empty());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                clinicalService.createCondition(patientFhirId, request, doctorCurrentUser));

        assertEquals("Author not found", ex.getMessage());
        verify(fhirClient.create(), never()).resource(any(IBaseResource.class));
    }

    @Test
    void createCondition_whenValidWithoutNote_shouldNotAddNoteAnnotation() {
        CreateConditionRequest request = new CreateConditionRequest("Förkylning", "   ");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenReturn(new Patient());
        when(userRepository.findById(doctorUserId)).thenReturn(Optional.of(doctorDbUser));

        MethodOutcome outcome = new MethodOutcome();
        outcome.setId(new IdType("Condition", "cond-no-note"));

        ICreate createMock = mock(ICreate.class);
        ICreateTyped createTypedMock = mock(ICreateTyped.class);
        when(fhirClient.create()).thenReturn(createMock);
        when(createMock.resource(any(Condition.class))).thenReturn(createTypedMock);
        when(createTypedMock.execute()).thenReturn(outcome);

        ConditionDto result = clinicalService.createCondition(patientFhirId, request, doctorCurrentUser);

        assertNotNull(result);
        assertEquals("", result.note());

        ArgumentCaptor<Condition> conditionCaptor = ArgumentCaptor.forClass(Condition.class);
        verify(createMock).resource(conditionCaptor.capture());
        assertTrue(conditionCaptor.getValue().getNote().isEmpty(), "Condition should not have note annotations if blank");
    }

    @Test
    void createCondition_whenValidWithNote_shouldStampAuthorAndTagsAndPersist() {
        CreateConditionRequest request = new CreateConditionRequest("Hypertoni", "Måttlig förhöjning");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenReturn(new Patient());
        when(userRepository.findById(doctorUserId)).thenReturn(Optional.of(doctorDbUser));

        MethodOutcome outcome = new MethodOutcome();
        outcome.setId(new IdType("Condition", "cond-101"));

        ICreate createMock = mock(ICreate.class);
        ICreateTyped createTypedMock = mock(ICreateTyped.class);
        when(fhirClient.create()).thenReturn(createMock);
        when(createMock.resource(any(Condition.class))).thenReturn(createTypedMock);
        when(createTypedMock.execute()).thenReturn(outcome);

        ConditionDto result = clinicalService.createCondition(patientFhirId, request, doctorCurrentUser);

        assertNotNull(result);
        assertEquals("cond-101", result.id());
        assertEquals("Hypertoni", result.display());
        assertEquals("Viktor Bergman", result.authorName());

        ArgumentCaptor<Condition> conditionCaptor = ArgumentCaptor.forClass(Condition.class);
        verify(createMock).resource(conditionCaptor.capture());
        Condition captured = conditionCaptor.getValue();

        assertEquals("Patient/" + patientFhirId, captured.getSubject().getReference());
        assertEquals("Hypertoni", captured.getCode().getText());
        assertEquals("active", captured.getClinicalStatus().getCodingFirstRep().getCode());
        assertEquals("confirmed", captured.getVerificationStatus().getCodingFirstRep().getCode());
        assertEquals("Practitioner/doc-fhir-42", captured.getRecorder().getReference());
        assertEquals("Viktor Bergman", captured.getRecorder().getDisplay());
        assertEquals("Måttlig förhöjning", captured.getNoteFirstRep().getText());

        boolean hasTag = captured.getMeta().getTag().stream()
                .anyMatch(t -> "https://journal-app.kth.se/skassab".equals(t.getSystem())
                        && "journalsystem".equals(t.getCode()));
        assertTrue(hasTag, "Expected condition to contain the journalsystem tag");
    }

    // =========================================================================
    // 5. Tests for createNote() & Validation Edge Cases
    // =========================================================================

    @Test
    void createNote_whenTextIsBlankOrNull_shouldThrowIllegalArgumentException() {
        IllegalArgumentException ex1 = assertThrows(IllegalArgumentException.class, () ->
                clinicalService.createNote(patientFhirId, null, doctorCurrentUser));
        assertEquals("Note text cannot be blank", ex1.getMessage());

        IllegalArgumentException ex2 = assertThrows(IllegalArgumentException.class, () ->
                clinicalService.createNote(patientFhirId, new CreateNoteRequest(null), doctorCurrentUser));
        assertEquals("Note text cannot be blank", ex2.getMessage());

        IllegalArgumentException ex3 = assertThrows(IllegalArgumentException.class, () ->
                clinicalService.createNote(patientFhirId, new CreateNoteRequest("   "), doctorCurrentUser));
        assertEquals("Note text cannot be blank", ex3.getMessage());

        verifyNoInteractions(fhirClient);
    }

    @Test
    void createNote_whenPatientDoesNotExist_shouldThrowEntityNotFoundException() {
        CreateNoteRequest request = new CreateNoteRequest("Patient mår bra efter ingreppet.");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenThrow(new ResourceNotFoundException("Patient not found"));

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                clinicalService.createNote(patientFhirId, request, doctorCurrentUser));

        assertTrue(ex.getMessage().contains("Patient not found: " + patientFhirId));
    }

    @Test
    void createNote_whenAuthorNotFoundInDb_shouldThrowEntityNotFoundException() {
        CreateNoteRequest request = new CreateNoteRequest("Anteckning");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenReturn(new Patient());
        when(userRepository.findById(doctorUserId)).thenReturn(Optional.empty());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
                clinicalService.createNote(patientFhirId, request, doctorCurrentUser));

        assertEquals("Author not found", ex.getMessage());
    }

    @Test
    void createNote_whenValid_shouldCreateObservationWithAuthorAndTag() {
        CreateNoteRequest request = new CreateNoteRequest("Patient mår bra efter ingreppet.");
        when(fhirClient.read().resource(Patient.class).withId(patientFhirId).execute())
                .thenReturn(new Patient());
        when(userRepository.findById(doctorUserId)).thenReturn(Optional.of(doctorDbUser));

        MethodOutcome outcome = new MethodOutcome();
        outcome.setId(new IdType("Observation", "obs-202"));

        ICreate createMock = mock(ICreate.class);
        ICreateTyped createTypedMock = mock(ICreateTyped.class);
        when(fhirClient.create()).thenReturn(createMock);
        when(createMock.resource(any(Observation.class))).thenReturn(createTypedMock);
        when(createTypedMock.execute()).thenReturn(outcome);

        ObservationDto result = clinicalService.createNote(patientFhirId, request, doctorCurrentUser);

        assertNotNull(result);
        assertEquals("obs-202", result.id());
        assertEquals("Patient mår bra efter ingreppet.", result.value());
        assertEquals("Viktor Bergman", result.authorName());

        ArgumentCaptor<Observation> obsCaptor = ArgumentCaptor.forClass(Observation.class);
        verify(createMock).resource(obsCaptor.capture());
        Observation captured = obsCaptor.getValue();

        assertEquals(Observation.ObservationStatus.FINAL, captured.getStatus());
        assertEquals("Patient/" + patientFhirId, captured.getSubject().getReference());
        assertEquals("Anteckning", captured.getCode().getText());
        assertEquals("Patient mår bra efter ingreppet.", ((StringType) captured.getValue()).getValue());
        assertEquals("Practitioner/doc-fhir-42", captured.getPerformerFirstRep().getReference());
        assertEquals("Viktor Bergman", captured.getPerformerFirstRep().getDisplay());

        boolean hasTag = captured.getMeta().getTag().stream()
                .anyMatch(t -> "https://journal-app.kth.se/skassab".equals(t.getSystem())
                        && "journalsystem".equals(t.getCode()));
        assertTrue(hasTag, "Expected observation note to contain the journalsystem tag");
    }
}
