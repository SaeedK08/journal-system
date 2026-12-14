# ==============================================================================
# Scenario 01: Keycloak OIDC Auth, User Sync, FHIR Identity Lookup & Access Control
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
# 4. Obtain Patient JWT from Keycloak & Sync with user-service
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
[Asserts]
jsonpath "$.access_token" exists
jsonpath "$.token_type" == "Bearer"

POST {{host}}/api/users/sync
Authorization: Bearer {{patient_token}}
HTTP 200
[Captures]
patient_id: jsonpath "$.id"
[Asserts]
jsonpath "$.role" == "PATIENT"
jsonpath "$.firstName" == "Emma Stina"
jsonpath "$.lastName" == "Gustafsson"
jsonpath "$.fhirId" == "{{patient_fhir_id}}"

# ------------------------------------------------------------------------------
# 5. Obtain Doctor JWT from Keycloak & Sync with user-service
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
[Asserts]
jsonpath "$.access_token" exists

POST {{host}}/api/users/sync
Authorization: Bearer {{doctor_token}}
HTTP 200
[Captures]
doctor_id: jsonpath "$.id"
[Asserts]
jsonpath "$.role" == "DOCTOR"
jsonpath "$.firstName" == "Viktor"
jsonpath "$.lastName" == "Bergman"
jsonpath "$.fhirId" == "{{doctor_fhir_id}}"

# ------------------------------------------------------------------------------
# 6. Keycloak rejects Bad Password (Negative Test -> 401)
# ------------------------------------------------------------------------------
POST {{keycloak_token_url}}
[Form]
grant_type: password
client_id: {{keycloak_client_id}}
username: {{doctor_email}}
password: this_is_a_deliberately_wrong_password
HTTP 401
[Asserts]
jsonpath "$.error" == "invalid_grant"

# ------------------------------------------------------------------------------
# 7. Keycloak rejects Unknown Email (Negative Test -> 401)
# ------------------------------------------------------------------------------
POST {{keycloak_token_url}}
[Form]
grant_type: password
client_id: {{keycloak_client_id}}
username: ghost_user_9999@kth.se
password: password123
HTTP 401
[Asserts]
jsonpath "$.error" == "invalid_grant"

# ------------------------------------------------------------------------------
# 8. Access Protected Endpoint Without Bearer Token (Negative Test -> 401)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/inbox
HTTP 401

# ------------------------------------------------------------------------------
# 9. Access Protected Endpoint With Forged/Invalid JWT (Negative Test -> 401)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/inbox
Authorization: Bearer invalid.jwt.token
HTTP 401
