# ==============================================================================
# Scenario 05: Reactive Search Workflow (Patients, Conditions, Practitioners & Encounters)
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Login as Doctor to obtain dynamic User ID & Name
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

# ------------------------------------------------------------------------------
# 2. Login as Patient to obtain dynamic User ID & Name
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
# 3. Unauthenticated search request is rejected (401)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson
HTTP 401
[Asserts]
jsonpath "$.message" contains "Unauthorized"

# ------------------------------------------------------------------------------
# 4. Patient is forbidden from using search endpoints (403)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 403

# ------------------------------------------------------------------------------
# 5. Doctor searches patients by name (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[*].id" contains "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 6. Doctor searches patients by condition (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?condition=Hypertension
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count > 0

# ------------------------------------------------------------------------------
# 7. Doctor searches patients by name AND condition concurrently (Mono.zip) (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson&condition=Akut
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[*].id" contains "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 8. Doctor searches practitioners by name and captures Practitioner FHIR ID
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners?name=Viktor
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Captures]
found_practitioner_id: jsonpath "$[0].id"
[Asserts]
jsonpath "$[0].firstName" == "Viktor"
jsonpath "$[0].lastName" == "Bergman"

# ------------------------------------------------------------------------------
# 9. Doctor retrieves all distinct patients treated by captured practitioner (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners/{{found_practitioner_id}}/patients
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count > 0

# ------------------------------------------------------------------------------
# 10. Doctor retrieves captured practitioner's encounters for a specific date (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners/{{found_practitioner_id}}/encounters?date=1970-08-29
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count > 0
jsonpath "$[0].periodStart" startsWith "1970-08-29"

# ------------------------------------------------------------------------------
# 11. Validation: missing search params -> 400
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 400

# ------------------------------------------------------------------------------
# 12. Validation: invalid date format -> 400
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners/{{found_practitioner_id}}/encounters?date=not-a-date
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 400
