# ==============================================================================
# Scenario 02: Clinical Workflow (Reads, Writes & Access Control)
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Login as Doctor to obtain dynamic User ID
# ------------------------------------------------------------------------------
POST {{host}}/api/auth/login
Content-Type: application/json
{
  "email": "{{doctor_email}}",
  "password": "{{doctor_password}}"
}
HTTP 200
[Captures]
doctor_id: jsonpath "$.id"
doctor_first_name: jsonpath "$.firstName"
doctor_last_name: jsonpath "$.lastName"
[Asserts]
jsonpath "$.role" == "DOCTOR"
jsonpath "$.firstName" == "Viktor"
jsonpath "$.lastName" == "Bergman"

# ------------------------------------------------------------------------------
# 2. Login as Patient to obtain dynamic User ID
# ------------------------------------------------------------------------------
POST {{host}}/api/auth/login
Content-Type: application/json
{
  "email": "{{patient_email}}",
  "password": "{{patient_password}}"
}
HTTP 200
[Captures]
patient_id: jsonpath "$.id"
patient_first_name: jsonpath "$.firstName"
patient_last_name: jsonpath "$.lastName"
[Asserts]
jsonpath "$.role" == "PATIENT"

# ------------------------------------------------------------------------------
# 3. Doctor reads Patient Demographics (Read Side)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/patients/{{patient_fhir_id}}
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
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
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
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
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.conditions" exists

# ------------------------------------------------------------------------------
# 6. Doctor writes a new Diagnosis / Condition (Write Side to HAPI FHIR)
# ------------------------------------------------------------------------------
POST {{host}}/api/clinical/patients/{{patient_fhir_id}}/conditions
Content-Type: application/json
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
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
Content-Type: application/json
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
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
Content-Type: application/json
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
{
  "diagnosis": "Obehörigt försök att sätta diagnos"
}
HTTP 403
[Asserts]
jsonpath "$.message" contains "Only clinical staff can create notes and diagnoses"

# ------------------------------------------------------------------------------
# 9. Security Negative Test: Patient attempts to read another Patient's record (Expect 403)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/patients/different-patient-fhir-id-9999/journal
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 403
[Asserts]
jsonpath "$.message" contains "Not authorized to access other patients' records"

# ------------------------------------------------------------------------------
# 10. Validation Negative Test: Blank diagnosis is rejected (Expect 400)
# ------------------------------------------------------------------------------
POST {{host}}/api/clinical/patients/{{patient_fhir_id}}/conditions
Content-Type: application/json
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
{
  "diagnosis": "   "
}
HTTP 400
[Asserts]
jsonpath "$.message" == "Diagnosis cannot be blank"
