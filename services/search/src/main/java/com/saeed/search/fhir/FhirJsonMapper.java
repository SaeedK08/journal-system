package com.saeed.search.fhir;

import com.saeed.search.dto.EncounterSummaryDto;
import com.saeed.search.dto.PatientSummaryDto;
import com.saeed.search.dto.PractitionerSummaryDto;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

@Component
public class FhirJsonMapper {

    private static final String PERSONNUMMER_SYSTEM = "http://electronichealth.se/identifier/personnummer";

    public List<JsonNode> extractResources(JsonNode bundle, String resourceType) {
        List<JsonNode> resources = new ArrayList<>();
        JsonNode entries = bundle.path("entry");
        if (!entries.isArray()) {
            return resources;
        }
        for (JsonNode entry : entries) {
            JsonNode resource = entry.path("resource");
            if (resourceType.equals(resource.path("resourceType").asString(""))) {
                resources.add(resource);
            }
        }
        return resources;
    }

    public PatientSummaryDto toPatientSummary(JsonNode patient) {
        NameParts name = extractName(patient);
        return new PatientSummaryDto(
                patient.path("id").asString(""),
                name.firstName(),
                name.lastName(),
                extractPersonnummer(patient),
                patient.path("gender").asString(""),
                patient.path("birthDate").asString("")
        );
    }

    public PractitionerSummaryDto toPractitionerSummary(JsonNode practitioner) {
        NameParts name = extractName(practitioner);
        return new PractitionerSummaryDto(
                practitioner.path("id").asString(""),
                name.firstName(),
                name.lastName(),
                practitioner.path("gender").asString("")
        );
    }

    public EncounterSummaryDto toEncounterSummary(JsonNode encounter) {
        String subjectRef = encounter.path("subject").path("reference").asString("");
        String patientId = subjectRef.startsWith("Patient/")
                ? subjectRef.substring("Patient/".length())
                : subjectRef;

        return new EncounterSummaryDto(
                encounter.path("id").asString(""),
                encounter.path("status").asString(""),
                encounter.path("class").path("code").asString(""),
                extractCodeableDisplay(encounter.path("type").path(0)),
                extractCodeableDisplay(encounter.path("reasonCode").path(0)),
                encounter.path("period").path("start").asString(""),
                encounter.path("period").path("end").asString(""),
                patientId,
                encounter.path("subject").path("display").asString(""),
                encounter.path("serviceProvider").path("display").asString("")
        );
    }

    private NameParts extractName(JsonNode resource) {
        JsonNode names = resource.path("name");
        if (!names.isArray() || names.isEmpty()) {
            return new NameParts("", "");
        }

        JsonNode chosen = names.path(0);
        for (JsonNode n : names) {
            if ("official".equals(n.path("use").asString(""))) {
                chosen = n;
                break;
            }
        }

        List<String> givenParts = new ArrayList<>();
        JsonNode given = chosen.path("given");
        if (given.isArray()) {
            for (JsonNode g : given) {
                String val = g.asString("").trim();
                if (!val.isEmpty()) {
                    givenParts.add(val);
                }
            }
        }

        String firstName = String.join(" ", givenParts);
        String lastName = chosen.path("family").asString("").trim();

        // Fallback if a Practitioner only provides free-text name.text
        if (firstName.isEmpty() && lastName.isEmpty()) {
            firstName = chosen.path("text").asString("").trim();
        }

        return new NameParts(firstName, lastName);
    }

    private String extractPersonnummer(JsonNode patient) {
        JsonNode identifiers = patient.path("identifier");
        if (!identifiers.isArray()) {
            return "";
        }
        for (JsonNode identifier : identifiers) {
            if (PERSONNUMMER_SYSTEM.equals(identifier.path("system").asString(""))) {
                return identifier.path("value").asString("");
            }
        }
        return "";
    }

    private String extractCodeableDisplay(JsonNode codeableConcept) {
        String text = codeableConcept.path("text").asString("").trim();
        if (!text.isEmpty()) {
            return text;
        }
        return codeableConcept.path("coding").path(0).path("display").asString("").trim();
    }

    private record NameParts(String firstName, String lastName) {}
}
