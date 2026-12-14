# ==============================================================================
# Scenario 05: Reactive Search Workflow (Patients, Conditions, Practitioners & Encounters)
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
# 3. Unauthenticated search request is rejected (401)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson
HTTP 401

# ------------------------------------------------------------------------------
# 4. Patient is forbidden from using search endpoints (403)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson
Authorization: Bearer {{patient_token}}
HTTP 403

# ------------------------------------------------------------------------------
# 5. Doctor searches patients by name (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[*].id" contains "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 6. Doctor searches patients by condition (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?condition=Hypertension
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count > 0

# ------------------------------------------------------------------------------
# 7. Doctor searches patients by name AND condition concurrently (Mono.zip) (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients?name=Gustafsson&condition=Akut
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[*].id" contains "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 8. Doctor searches practitioners by name and captures Practitioner FHIR ID
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners?name=Viktor
Authorization: Bearer {{doctor_token}}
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
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count > 0

# ------------------------------------------------------------------------------
# 10. Doctor retrieves captured practitioner's encounters for a specific date (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners/{{found_practitioner_id}}/encounters?date=1970-08-29
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count > 0
jsonpath "$[0].periodStart" startsWith "1970-08-29"

# ------------------------------------------------------------------------------
# 11. Validation: missing search params -> 400
# ------------------------------------------------------------------------------
GET {{host}}/api/search/patients
Authorization: Bearer {{doctor_token}}
HTTP 400

# ------------------------------------------------------------------------------
# 12. Validation: invalid date format -> 400
# ------------------------------------------------------------------------------
GET {{host}}/api/search/practitioners/{{found_practitioner_id}}/encounters?date=not-a-date
Authorization: Bearer {{doctor_token}}
HTTP 400
