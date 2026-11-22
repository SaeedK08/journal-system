# ==============================================================================
# Scenario 01: Authentication, FHIR Identity Lookup & Access Control
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Lookup a Patient in FHIR by Swedish Personnummer (Open Endpoint)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/lookup?identifier={{patient_ssn}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.role" == "PATIENT"
jsonpath "$.firstName" == "Emma Stina"
jsonpath "$.lastName" == "Gustafsson"
jsonpath "$.fhirId" == "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 2. Lookup a Staff/Practitioner in FHIR by Identifier (Open Endpoint)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/lookup?identifier=doctor-1
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.firstName" == "Anna"
jsonpath "$.lastName" == "Johnson"
jsonpath "$.role" == "STAFF"

# ------------------------------------------------------------------------------
# 3. Lookup Non-Existent Identifier (Negative Test -> 404)
# ------------------------------------------------------------------------------
GET {{host}}/api/clinical/lookup?identifier=00000000-0000
HTTP 404
[Asserts]
jsonpath "$.message" contains "No patient or practitioner found"

# ------------------------------------------------------------------------------
# 4. Login with Valid Patient Credentials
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
[Asserts]
jsonpath "$.role" == "PATIENT"
jsonpath "$.firstName" == "Emma Stina"
jsonpath "$.lastName" == "Gustafsson"
jsonpath "$.fhirId" == "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 5. Login with Valid Doctor Credentials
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
[Asserts]
jsonpath "$.role" == "DOCTOR"
jsonpath "$.firstName" == "Viktor"
jsonpath "$.lastName" == "Bergman"
jsonpath "$.fhirId" == "{{doctor_fhir_id}}"

# ------------------------------------------------------------------------------
# 6. Login with Bad Password (Negative Test -> 401)
# ------------------------------------------------------------------------------
POST {{host}}/api/auth/login
Content-Type: application/json
{
  "email": "{{doctor_email}}",
  "password": "this_is_a_deliberately_wrong_password"
}
HTTP 401
[Asserts]
jsonpath "$.message" == "Invalid email or password"

# ------------------------------------------------------------------------------
# 7. Login with Unknown Email (Negative Test -> 401)
# ------------------------------------------------------------------------------
POST {{host}}/api/auth/login
Content-Type: application/json
{
  "email": "ghost_user_9999@kth.se",
  "password": "password123"
}
HTTP 401
[Asserts]
jsonpath "$.message" == "Invalid email or password"

# ------------------------------------------------------------------------------
# 8. Access Protected Endpoint Without Auth Headers (Negative Test -> 401)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/inbox
HTTP 401
[Asserts]
jsonpath "$.message" contains "Unauthorized: Missing auth headers"
