# ==============================================================================
# Scenario 03: Patient-Staff Messaging & Threaded Conversation Flow
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Login as Patient to capture Patient User ID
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
# 2. Login as Doctor to capture Doctor User ID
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
# 3. Patient queries available clinical recipients
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/recipients
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[?(@.role=='DOCTOR')].firstName" contains "Viktor"

# ------------------------------------------------------------------------------
# 4. Patient initiates a new conversation thread with the Doctor
# ------------------------------------------------------------------------------
POST {{host}}/api/messages
Content-Type: application/json
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
{
  "recipientId": "{{doctor_id}}",
  "subject": "Fråga om Kåvepenin dosering",
  "content": "Hej Dr Bergman, ska jag ta tabletterna före eller efter maten?"
}
HTTP 201
[Captures]
initial_message_id: jsonpath "$.id"
conversation_id: jsonpath "$.conversationId"
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.id" exists
jsonpath "$.conversationId" exists
jsonpath "$.subject" == "Fråga om Kåvepenin dosering"
jsonpath "$.content" == "Hej Dr Bergman, ska jag ta tabletterna före eller efter maten?"
jsonpath "$.senderName" == "Emma Stina Gustafsson"
jsonpath "$.recipientName" == "Viktor Bergman"

# ------------------------------------------------------------------------------
# 5. Doctor checks Inbox and verifies the message arrived
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/inbox
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[?(@.conversationId=='{{conversation_id}}')].subject" contains "Fråga om Kåvepenin dosering"
jsonpath "$[?(@.conversationId=='{{conversation_id}}')].senderName" contains "Emma Stina Gustafsson"

# ------------------------------------------------------------------------------
# 6. Doctor replies to Patient's message (automatic recipient resolution & Sv: prefix)
# ------------------------------------------------------------------------------
POST {{host}}/api/messages/{{initial_message_id}}/reply
Content-Type: application/json
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
{
  "content": "Ta tabletterna i samband med måltid för bäst tolerans."
}
HTTP 201
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.conversationId" == "{{conversation_id}}"
jsonpath "$.subject" == "Sv: Fråga om Kåvepenin dosering"
jsonpath "$.content" == "Ta tabletterna i samband med måltid för bäst tolerans."
jsonpath "$.recipientId" == "{{patient_id}}"
jsonpath "$.senderId" == "{{doctor_id}}"

# ------------------------------------------------------------------------------
# 7. Patient views the full chronological thread (expects 2 messages)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/conversations/{{conversation_id}}
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$" count == 2
jsonpath "$[0].subject" == "Fråga om Kåvepenin dosering"
jsonpath "$[0].senderName" == "Emma Stina Gustafsson"
jsonpath "$[1].subject" == "Sv: Fråga om Kåvepenin dosering"
jsonpath "$[1].senderName" == "Viktor Bergman"

# ------------------------------------------------------------------------------
# 8. Security Negative Test: Doctor attempts to initiate conversation (Expect 403)
# ------------------------------------------------------------------------------
POST {{host}}/api/messages
Content-Type: application/json
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
{
  "recipientId": "{{patient_id}}",
  "subject": "Obehörigt initiativ",
  "content": "Läkare får inte initiera trådar."
}
HTTP 403
[Asserts]
jsonpath "$.message" == "Only patients can initiate new messages"

# ------------------------------------------------------------------------------
# 9. Security Negative Test: Doctor attempts to query recipients (Expect 403)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/recipients
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 403
[Asserts]
jsonpath "$.message" == "Only patients can query available recipients"

# ------------------------------------------------------------------------------
# 10. Security Negative Test: Outsider attempts to read private thread (Expect 403)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/conversations/{{conversation_id}}
X-User-Id: aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee
X-User-Role: PATIENT
X-User-FhirId: outsider-fhir-id
X-User-Name: Outsider
HTTP 403
[Asserts]
jsonpath "$.message" == "Not authorized to view this conversation"

# ------------------------------------------------------------------------------
# 11. Validation Negative Test: Cannot send message to self (Expect 400)
# ------------------------------------------------------------------------------
POST {{host}}/api/messages
Content-Type: application/json
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
{
  "recipientId": "{{patient_id}}",
  "subject": "Anteckning till mig själv",
  "content": "Detta ska inte vara tillåtet."
}
HTTP 400
[Asserts]
jsonpath "$.message" == "Cannot send message to yourself"
