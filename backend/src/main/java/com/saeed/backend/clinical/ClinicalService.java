package com.saeed.backend.clinical;

import ca.uhn.fhir.rest.api.MethodOutcome;
import ca.uhn.fhir.rest.client.api.IGenericClient;
import ca.uhn.fhir.rest.server.exceptions.ResourceNotFoundException;
import com.saeed.backend.auth.User;
import com.saeed.backend.auth.UserRepository;
import com.saeed.backend.clinical.dto.*;
import com.saeed.backend.common.security.CurrentUser;
import com.saeed.backend.common.security.Role;
import jakarta.persistence.EntityNotFoundException;
import org.hl7.fhir.r4.model.*;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Service
public class ClinicalService {
    private final IGenericClient fhirClient;
    private final UserRepository userRepository;

    public ClinicalService(IGenericClient fhirClient, UserRepository userRepository) {
        this.fhirClient = fhirClient;
        this.userRepository = userRepository;
    }

    public Optional<ClinicalIdentity> lookupByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) return Optional.empty();
        Bundle patientBundle = fhirClient.search()
                .forResource(Patient.class)
                .where(Patient.IDENTIFIER.exactly().code(identifier))
                .returnBundle(Bundle.class)
                .execute();

        if (patientBundle.hasEntry() && !patientBundle.getEntry().isEmpty()) {
            Patient patient = (Patient) patientBundle.getEntry().get(0).getResource();
            return Optional.of(toIdentity(patient));
        }
        Bundle practitionerBundle = fhirClient.search()
                .forResource(Practitioner.class)
                .where(Practitioner.IDENTIFIER.exactly().code(identifier))
                .returnBundle(Bundle.class)
                .execute();

        if (practitionerBundle.hasEntry() && !practitionerBundle.getEntry().isEmpty()) {
            Practitioner practitioner = (Practitioner) practitionerBundle.getEntry().get(0).getResource();
            return Optional.of(toIdentity(practitioner));
        }

        return Optional.empty();
    }

    public Optional<PatientDetailsDto> getPatientDetails(String patientFhirId) {
        if (patientFhirId == null || patientFhirId.isBlank()) return Optional.empty();

        try {
            Patient patient =  fhirClient.read()
                    .resource(Patient.class)
                    .withId(patientFhirId)
                    .execute();
            return Optional.of(toPatientDetailsDto(patient));
        } catch (ResourceNotFoundException e) {
            return Optional.empty();
        }
    }

    public PatientJournalDto getPatientJournal(String patientFhirId) {
        if (patientFhirId == null || patientFhirId.isBlank())
            return new PatientJournalDto(List.of(), List.of(), List.of());

        Bundle conditionBundle = fhirClient.search()
                .forResource(Condition.class)
                .where(Condition.PATIENT.hasId(patientFhirId))
                .count(100)
                .returnBundle(Bundle.class)
                .execute();
        List<ConditionDto> conditions = conditionBundle.hasEntry() ?
            conditionBundle.getEntry().stream().map(c -> toConditionDto((Condition) c.getResource())).toList()
            : List.of();

        Bundle encounterBundle = fhirClient.search()
                .forResource(Encounter.class)
                .where(Encounter.PATIENT.hasId(patientFhirId))
                .count(100)
                .returnBundle(Bundle.class)
                .execute();
        List<EncounterDto> encounters = encounterBundle.hasEntry() ?
            encounterBundle.getEntry().stream().map(c -> toEncounterDto((Encounter) c.getResource())).toList()
            : List.of();

        Bundle observationBundle = fhirClient.search()
                .forResource(Observation.class)
                .where(Observation.PATIENT.hasId(patientFhirId))
                .count(100)
                .returnBundle(Bundle.class)
                .execute();
        List<ObservationDto> observations = observationBundle.hasEntry() ?
            observationBundle.getEntry().stream().map(c -> toObservationDto((Observation) c.getResource())).toList()
            : List.of();

        return  new PatientJournalDto(conditions, encounters, observations);
    }

    public ConditionDto createCondition(String patientFhirId, CreateConditionRequest request, CurrentUser currentUser) {
        if (request == null || request.diagnosis() == null || request.diagnosis().isBlank()) {
            throw new IllegalArgumentException("Diagnosis cannot be blank");
        }

        assertPatientExists(patientFhirId);
        String authorName = getAuthorFullName(currentUser);

        Condition condition = new Condition();
        condition.setSubject(new Reference("Patient/" + patientFhirId));

        CodeableConcept code = new CodeableConcept();
        code.setText(request.diagnosis().trim());
        condition.setCode(code);

        CodeableConcept clinicalStatus = new CodeableConcept();
        clinicalStatus.addCoding(
                new Coding("http://terminology.hl7.org/CodeSystem/condition-clinical",
                        "active",
                        "Active"));
        condition.setClinicalStatus(clinicalStatus);

        CodeableConcept verificationStatus = new CodeableConcept();
        verificationStatus.addCoding(
                new Coding("http://terminology.hl7.org/CodeSystem/condition-ver-status",
                        "confirmed",
                        "Confirmed"));
        condition.setVerificationStatus(verificationStatus);

        condition.setRecordedDate(new Date());

        Reference recorder = new Reference("Practitioner/" + currentUser.fhirId());
        recorder.setDisplay(authorName);
        condition.setRecorder(recorder);

        if (request.note() != null && !request.note().isBlank()) {
            condition.addNote(new Annotation().setText(request.note().trim()));
        }

        condition.getMeta().addTag("https://journal-app.kth.se/skassab", "journalsystem", "Journal App");

        MethodOutcome outcome = fhirClient.create().resource(condition).execute();
        condition.setId(outcome.getId());
        return toConditionDto(condition);
    }

    public ObservationDto createNote(String patientFhirId, CreateNoteRequest request, CurrentUser currentUser) {
        if (request == null || request.text() == null || request.text().isBlank()) {
            throw new IllegalArgumentException("Note text cannot be blank");
        }

        assertPatientExists(patientFhirId);
        String authorName = getAuthorFullName(currentUser);

        Observation observation = new Observation();

        observation.setStatus(Observation.ObservationStatus.FINAL);
        observation.setSubject(new Reference("Patient/" + patientFhirId));
        observation.setValue(new StringType(request.text()));
        observation.setEffective(new DateTimeType(new Date()));

        CodeableConcept code = new CodeableConcept();
        code.setText("Anteckning");
        observation.setCode(code);

        Reference performer = new Reference("Practitioner/" + currentUser.fhirId());
        performer.setDisplay(authorName);
        observation.addPerformer(performer);

        observation.getMeta().addTag("https://journal-app.kth.se/skassab", "journalsystem", "Journal App");

        MethodOutcome outcome = fhirClient.create().resource(observation).execute();
        observation.setId(outcome.getId());
        return toObservationDto(observation);
    }

    private void assertPatientExists(String patientFhirId) {
        try {
            fhirClient.read()
                    .resource(Patient.class)
                    .withId(patientFhirId)
                    .execute();
        } catch (ResourceNotFoundException e) {
            throw new EntityNotFoundException("Patient not found: " + patientFhirId);
        }
    }

    private String getAuthorFullName(CurrentUser currentUser) {
        User author = userRepository.findById(currentUser.id())
                .orElseThrow(() -> new EntityNotFoundException("Author not found"));
        return author.getFirstName() + " " + author.getLastName();
    }

    private ClinicalIdentity toIdentity(Patient patient) {
        HumanName name = patient.getNameFirstRep();
        String firstName = name.hasGiven() ? name.getGivenAsSingleString() : "";
        String lastName = name.hasFamily() ? name.getFamily() : "";
        return new ClinicalIdentity(
                patient.getIdElement().getIdPart(),
                firstName,
                lastName,
                Role.PATIENT
        );
    }

    private ClinicalIdentity toIdentity(Practitioner practitioner) {
        HumanName name = practitioner.getNameFirstRep();
        String firstName = name.hasGiven() ? name.getGivenAsSingleString() : "";
        String lastName = name.hasFamily() ? name.getFamily() : "";

        // Check tags: in Synthea/KTH data, doctors have tag code "doctor"
        boolean isDoctor = practitioner.hasMeta() && practitioner.getMeta().getTag().stream()
                .anyMatch(tag -> "doctor".equalsIgnoreCase(tag.getCode()));

        return new ClinicalIdentity(
                practitioner.getIdElement().getIdPart(),
                firstName,
                lastName,
                isDoctor ? Role.DOCTOR : Role.STAFF
        );
    }

    private PatientDetailsDto toPatientDetailsDto(Patient patient) {
        HumanName name = patient.getNameFirstRep();
        String firstName = name.hasGiven() ? name.getGivenAsSingleString() : "";
        String lastName = name.hasFamily() ? name.getFamily() : "";

        String personnummer = patient.getIdentifier().stream()
                .filter(identifier -> "http://electronichealth.se/identifier/personnummer".equals(identifier.getSystem()))
                .map(Identifier::getValue)
                .findFirst()
                .orElse(patient.hasIdentifier() ? patient.getIdentifierFirstRep().getValue() : "");

        String gender = patient.hasGender() ? patient.getGender().toCode() : "";
        String birthDate = patient.hasBirthDate() ? patient.getBirthDateElement().asStringValue() : "";

        String phone = patient.getTelecom().stream()
                .filter(telecom -> ContactPoint.ContactPointSystem.PHONE.equals(telecom.getSystem()))
                .map(ContactPoint::getValue)
                .findFirst()
                .orElse("");

        String address = "";
        if (patient.hasAddress() && !patient.getAddress().isEmpty()) {
            Address addr =  patient.getAddressFirstRep();
            String line = addr.hasLine() ? String.join(", ", addr.getLine().stream().map(StringType::getValue).toList()) : "";
            String postal = addr.hasPostalCode() ? addr.getPostalCode() : "";
            String city = addr.hasCity() ? addr.getCity() : "";
            address = (line + ", " + postal + ", " + city).trim();
        }

        String maritalStatus = patient.hasMaritalStatus()
                ? (patient.getMaritalStatus().hasText() ? patient.getMaritalStatus().getText()
                : (patient.getMaritalStatus().hasCoding() ? patient.getMaritalStatus().getCodingFirstRep().getDisplay() :
                ""))
                : "";

        String language = (patient.hasCommunication() && !patient.getCommunication().isEmpty())
                ? (patient.getCommunicationFirstRep().getLanguage().hasText() ?
                patient.getCommunicationFirstRep().getLanguage().getText()
                : (patient.getCommunicationFirstRep().getLanguage().hasCoding() ?
                patient.getCommunicationFirstRep().getLanguage().getCodingFirstRep().getDisplay() : ""))
                : "";

        return new PatientDetailsDto(
                patient.getIdElement().getIdPart(),
                firstName,
                lastName,
                personnummer,
                gender,
                birthDate,
                phone,
                address,
                maritalStatus,
                language
        );
    }

    private ConditionDto toConditionDto(Condition condition) {
        String code = condition.hasCode() && condition.getCode().hasCoding()
                ? condition.getCode().getCodingFirstRep().getCode()
                : "";

        String display = condition.hasCode()
                ? (condition.getCode().hasText() ? condition.getCode().getText()
                    : (condition.getCode().hasCoding() ? condition.getCode().getCodingFirstRep().getDisplay() : "Unknown"))
                : "Unknown";

        String clinicalStatus = condition.hasClinicalStatus() && condition.getClinicalStatus().hasCoding()
                ? condition.getClinicalStatus().getCodingFirstRep().getCode()
                : "unknown";

        String date = condition.hasRecordedDate()
                ? condition.getRecordedDateElement().asStringValue()
                : (condition.hasOnsetDateTimeType() ? condition.getOnsetDateTimeType().asStringValue() : "");

        String endDate = condition.hasAbatementDateTimeType()
                ? condition.getAbatementDateTimeType().asStringValue()
                : "";

        String authorId = "";
        String authorName = "";
        if (condition.hasRecorder()) {
            authorId = condition.getRecorder().hasReference()
                    ? new IdType(condition.getRecorder().getReference()).getIdPart()
                    : "";
            authorName = condition.getRecorder().hasDisplay()
                    ? condition.getRecorder().getDisplay()
                    : "";
        }

        String note = condition.hasNote() && !condition.getNote().isEmpty()
                ? condition.getNoteFirstRep().getText()
                : "";

        return new ConditionDto(condition.getIdElement().getIdPart(), code, display, clinicalStatus, date, endDate, note, authorId,
                authorName);
    }

    private ObservationDto toObservationDto(Observation observation) {
        String code = observation.hasCode() && observation.getCode().hasCoding()
                ? observation.getCode().getCodingFirstRep().getCode()
                : "";

        String category = observation.hasCategory() && !observation.getCategory().isEmpty() && observation.getCategoryFirstRep().hasCoding()
                ? observation.getCategoryFirstRep().getCodingFirstRep().getCode()
                : "general";

        String display = observation.hasCode()
                ? (observation.getCode().hasText() ? observation.getCode().getText()
                : (observation.getCode().hasCoding() ? observation.getCode().getCodingFirstRep().getDisplay() : "Observation"))
                : "Observation";

        String value = "";
        if (observation.hasValueQuantity()) {
            Quantity q = observation.getValueQuantity();
            value = (q.hasValue() ? q.getValue().toPlainString() : "") + (q.hasUnit() ? " " + q.getUnit() : "");
        } else if (observation.hasComponent() && !observation.getComponent().isEmpty()) {
            // e.g. Blood Pressure: Systolic and Diastolic
            List<String> parts = observation.getComponent().stream()
                    .filter(c -> c.hasValueQuantity())
                    .map(c -> {
                        String compName = c.hasCode() ? (c.getCode().hasText() ? c.getCode().getText() :
                                c.getCode().getCodingFirstRep().getDisplay()) : "";
                        Quantity q = c.getValueQuantity();
                        return compName + ": " + q.getValue().toPlainString() + (q.hasUnit() ? " " + q.getUnit() : "");
                    })
                    .toList();
            value = String.join(", ", parts);
        } else if (observation.hasValueStringType()) {
            value = observation.getValueStringType().getValue();
        } else if (observation.hasValueCodeableConcept()) {
            value = observation.getValueCodeableConcept().hasText()
                    ? observation.getValueCodeableConcept().getText()
                    : observation.getValueCodeableConcept().getCodingFirstRep().getDisplay();
        }
            String note = observation.hasNote() && !observation.getNote().isEmpty()
                    ? observation.getNoteFirstRep().getText()
                    : "";

            String date = observation.hasEffectiveDateTimeType()
                    ? observation.getEffectiveDateTimeType().asStringValue()
                    : (observation.hasIssued() ? observation.getIssuedElement().asStringValue() : "");

            String authorId = "";
            String authorName = "";
            if (observation.hasPerformer() && !observation.getPerformer().isEmpty()) {
                Reference performer = observation.getPerformerFirstRep();
                authorId = performer.hasReference() ? new IdType(performer.getReference()).getIdPart() : "";
                authorName = performer.hasDisplay() ? performer.getDisplay() : "";
            }

            return new ObservationDto(observation.getIdElement().getIdPart(), code, category, display, value.trim(), note, date, authorId,
                    authorName);
    }

    private EncounterDto toEncounterDto(Encounter encounter) {
        String type = encounter.hasType() && !encounter.getType().isEmpty()
                ? (encounter.getTypeFirstRep().hasText() ? encounter.getTypeFirstRep().getText() :
                encounter.getTypeFirstRep().getCodingFirstRep().getDisplay())
                : "Consultation";

        String classCode = encounter.hasClass_() && encounter.getClass_().hasCode()
                ? encounter.getClass_().getCode()
                : "";

        String reason = encounter.hasReasonCode() && !encounter.getReasonCode().isEmpty()
                ? (encounter.getReasonCodeFirstRep().hasText() ? encounter.getReasonCodeFirstRep().getText() :
                encounter.getReasonCodeFirstRep().getCodingFirstRep().getDisplay())
                : "";

        String periodStart = encounter.hasPeriod() && encounter.getPeriod().hasStart()
                ? encounter.getPeriod().getStartElement().asStringValue()
                : "";

        String periodEnd = encounter.hasPeriod() && encounter.getPeriod().hasEnd()
                ? encounter.getPeriod().getEndElement().asStringValue()
                : "";

        String practitionerId = "";
        String practitionerName = "";
        if (encounter.hasParticipant() && !encounter.getParticipant().isEmpty()) {
            Encounter.EncounterParticipantComponent p = encounter.getParticipantFirstRep();
            if (p.hasIndividual()) {
                practitionerId = p.getIndividual().hasReference() ? new IdType(p.getIndividual().getReference()).getIdPart() :
                        "";
                practitionerName = p.getIndividual().hasDisplay() ? p.getIndividual().getDisplay() : "";
            }
        }

        String patientId = encounter.hasSubject() && encounter.getSubject().hasReference()
                ? new IdType(encounter.getSubject().getReference()).getIdPart()
                : "";
        String patientName = encounter.hasSubject() && encounter.getSubject().hasDisplay()
                ? encounter.getSubject().getDisplay()
                : "";

        String organizationName = encounter.hasServiceProvider() && encounter.getServiceProvider().hasDisplay()
                ? encounter.getServiceProvider().getDisplay()
                : "";

        return new EncounterDto(
                encounter.getIdElement().getIdPart(),
                type,
                classCode,
                reason,
                periodStart,
                periodEnd,
                practitionerId,
                practitionerName,
                patientId,
                patientName,
                organizationName
        );
    }
}
