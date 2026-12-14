# ==============================================================================
# Scenario 02: Clinical Workflow (Reads, Writes & JWT RBAC Access Control)
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Obtain Doctor JWT from Keycloak
# ------------------------------------------------------------------------------
POST {{keycloak_token_url}}
[Form]
grant_type: password
client_id: {{keycloak_client_id}}
username: {{doctor_email}}
password: {{doctor_password}}
HTTP 200
[Captures]
doctor_token: jsonpath "$.access_token"

# ------------------------------------------------------------------------------
# 2. Obtain Patient JWT from Keycloak
# ------------------------------------------------------------------------------
POST {{keycloak_token_url}}
[Form]
grant_type: password
client_id: {{keycloak_client_id}}
username: {{patient_email}}
password: {{patient_password}}
HTTP 200
[Captures]
patient_token: jsonpath "$.access_token"

# ------------------------------------------------------------------------------
# 3. Doctor reads Patient Demographics (Read Side)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/patients/{{patient_fhir_id}}
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.id" == "{{patient_fhir_id}}"
jsonpath "$.firstName" == "Emma Stina"
jsonpath "$.lastName" == "Gustafsson"
jsonpath "$.personnummer" == "{{patient_ssn}}"
jsonpath "$.gender" == "female"

# ------------------------------------------------------------------------------
# 4. Doctor reads Patient Journal (Read Side: Conditions, Encounters, Observations)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/patients/{{patient_fhir_id}}/journal
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.conditions" exists
jsonpath "$.encounters" exists
jsonpath "$.observations" exists

# ------------------------------------------------------------------------------
# 5. Patient reads their own Journal (Patient Self-Service Access)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/patients/{{patient_fhir_id}}/journal
Authorization: Bearer {{patient_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.conditions" exists

# ------------------------------------------------------------------------------
# 6. Doctor writes a new Diagnosis / Condition (Write Side to HAPI FHIR)
# ------------------------------------------------------------------------------
POST {{host}}/api/clinical/patients/{{patient_fhir_id}}/conditions
Authorization: Bearer {{doctor_token}}
Content-Type: application/json
{
  "diagnosis": "Akut faryngit (Halsfluss)",
  "note": "Patient uppvisar rodnat svalg och feber sedan 2 dagar."
}
HTTP 201
[Captures]
created_condition_id: jsonpath "$.id"
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.id" exists
jsonpath "$.display" == "Akut faryngit (Halsfluss)"
jsonpath "$.clinicalStatus" == "active"
jsonpath "$.authorName" == "Viktor Bergman"
jsonpath "$.note" == "Patient uppvisar rodnat svalg och feber sedan 2 dagar."

# ------------------------------------------------------------------------------
# 7. Doctor writes a Clinical Progress Note / Observation (Write Side to HAPI FHIR)
# ------------------------------------------------------------------------------
POST {{host}}/api/clinical/patients/{{patient_fhir_id}}/notes
Authorization: Bearer {{doctor_token}}
Content-Type: application/json
{
  "text": "Strep-A snabbtest positivt. Ordinerar Kåvepenin 1g x 3 i 10 dagar."
}
HTTP 201
[Captures]
created_note_id: jsonpath "$.id"
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.id" exists
jsonpath "$.display" == "Anteckning"
jsonpath "$.value" == "Strep-A snabbtest positivt. Ordinerar Kåvepenin 1g x 3 i 10 dagar."
jsonpath "$.authorName" == "Viktor Bergman"

# ------------------------------------------------------------------------------
# 8. Security Negative Test: Patient attempts to write a Condition (Expect 403)
# ------------------------------------------------------------------------------
POST {{host}}/api/clinical/patients/{{patient_fhir_id}}/conditions
Authorization: Bearer {{patient_token}}
Content-Type: application/json
{
  "diagnosis": "Obehörigt försök att sätta diagnos"
}
HTTP 403

# ------------------------------------------------------------------------------
# 9. Security Negative Test: Patient attempts to read another Patient's record (Expect 403)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/patients/different-patient-fhir-id-9999/journal
Authorization: Bearer {{patient_token}}
HTTP 403
[Asserts]
jsonpath "$.message" contains "Not authorized to access other patients' records"

# ------------------------------------------------------------------------------
# 10. Validation Negative Test: Blank diagnosis is rejected (Expect 400)
# ------------------------------------------------------------------------------
POST {{host}}/api/clinical/patients/{{patient_fhir_id}}/conditions
Authorization: Bearer {{doctor_token}}
Content-Type: application/json
{
  "diagnosis": "   "
}
HTTP 400
[Asserts]
jsonpath "$.message" == "Diagnosis cannot be blank"
