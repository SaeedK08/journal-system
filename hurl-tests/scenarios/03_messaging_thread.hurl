# ==============================================================================
# Scenario 03: Patient-Staff Messaging & Kafka User Sync Flow
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Obtain Patient JWT from Keycloak & Sync (publishes Kafka user-synced event)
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

POST {{host}}/api/users/sync
Authorization: Bearer {{patient_token}}
HTTP 200
[Captures]
patient_id: jsonpath "$.id"
[Asserts]
jsonpath "$.role" == "PATIENT"

# ------------------------------------------------------------------------------
# 2. Obtain Doctor JWT from Keycloak & Sync (publishes Kafka user-synced event)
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

POST {{host}}/api/users/sync
Authorization: Bearer {{doctor_token}}
HTTP 200
[Captures]
doctor_id: jsonpath "$.id"
[Asserts]
jsonpath "$.role" == "DOCTOR"

# ------------------------------------------------------------------------------
# 3. Patient queries available clinical recipients (served from Kafka-synced message_users)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/recipients
Authorization: Bearer {{patient_token}}
[Options]
retry: 5
retry-interval: 500
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[?(@.role=='DOCTOR')].firstName" contains "Viktor"

# ------------------------------------------------------------------------------
# 4. Patient initiates a new conversation thread with the Doctor
# ------------------------------------------------------------------------------
POST {{host}}/api/messages
Authorization: Bearer {{patient_token}}
Content-Type: application/json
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
Authorization: Bearer {{doctor_token}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[?(@.conversationId=='{{conversation_id}}')].subject" contains "Fråga om Kåvepenin dosering"
jsonpath "$[?(@.conversationId=='{{conversation_id}}')].senderName" contains "Emma Stina Gustafsson"

# ------------------------------------------------------------------------------
# 6. Doctor replies to Patient's message (automatic recipient resolution & Sv: prefix)
# ------------------------------------------------------------------------------
POST {{host}}/api/messages/{{initial_message_id}}/reply
Authorization: Bearer {{doctor_token}}
Content-Type: application/json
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
Authorization: Bearer {{patient_token}}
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
Authorization: Bearer {{doctor_token}}
Content-Type: application/json
{
  "recipientId": "{{patient_id}}",
  "subject": "Obehörigt initiativ",
  "content": "Läkare får inte initiera trådar."
}
HTTP 403

# ------------------------------------------------------------------------------
# 9. Security Negative Test: Doctor attempts to query recipients (Expect 403)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/recipients
Authorization: Bearer {{doctor_token}}
HTTP 403

# ------------------------------------------------------------------------------
# 10. Security Negative Test: Forged/tampered JWT cannot read private thread (Expect 401)
# ------------------------------------------------------------------------------
GET {{host}}/api/messages/conversations/{{conversation_id}}
Authorization: Bearer forged.jwt.signature
HTTP 401

# ------------------------------------------------------------------------------
# 11. Validation Negative Test: Cannot send message to self (Expect 400)
# ------------------------------------------------------------------------------
POST {{host}}/api/messages
Authorization: Bearer {{patient_token}}
Content-Type: application/json
{
  "recipientId": "{{patient_id}}",
  "subject": "Anteckning till mig själv",
  "content": "Detta ska inte vara tillåtet."
}
HTTP 400
[Asserts]
jsonpath "$.message" == "Cannot send message to yourself"
