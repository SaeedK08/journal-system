# ==============================================================================
# Scenario 04: Image Workflow (Upload, Annotated Edit, Download & Access Control)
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
# 3. Unauthenticated request is rejected (401)
# ------------------------------------------------------------------------------
GET {{host}}/api/images/patients/{{patient_fhir_id}}
HTTP 401
[Asserts]
jsonpath "$.message" contains "Unauthorized"

# ------------------------------------------------------------------------------
# 4. Doctor uploads an original PNG image for Patient (201)
# ------------------------------------------------------------------------------
POST {{host}}/api/images/patients/{{patient_fhir_id}}
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
[Multipart]
file: file,fixtures/sample.png; image/png
HTTP 201
[Captures]
original_image_id: jsonpath "$.id"
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$.id" exists
jsonpath "$.patientFhirId" == "{{patient_fhir_id}}"
jsonpath "$.uploadedByUserId" == "{{doctor_id}}"
jsonpath "$.uploadedByName" == "{{doctor_first_name}} {{doctor_last_name}}"
jsonpath "$.fileName" endsWith "sample.png"
jsonpath "$.mimeType" == "image/png"
jsonpath "$.sizeBytes" == 70
jsonpath "$.originalImageId" == null
jsonpath "$.createdAt" exists

# ------------------------------------------------------------------------------
# 5. Doctor uploads an edited/annotated copy linked to originalImageId (201)
# ------------------------------------------------------------------------------
POST {{host}}/api/images/patients/{{patient_fhir_id}}
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
[Multipart]
file: file,fixtures/sample.png; image/png
originalImageId: {{original_image_id}}
HTTP 201
[Captures]
edited_image_id: jsonpath "$.id"
[Asserts]
jsonpath "$.id" != "{{original_image_id}}"
jsonpath "$.patientFhirId" == "{{patient_fhir_id}}"
jsonpath "$.originalImageId" == "{{original_image_id}}"

# ------------------------------------------------------------------------------
# 6. Patient is forbidden from uploading images (403)
# ------------------------------------------------------------------------------
POST {{host}}/api/images/patients/{{patient_fhir_id}}
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
[Multipart]
file: file,fixtures/sample.png; image/png
HTTP 403

# ------------------------------------------------------------------------------
# 7. Patient lists their own images (200) and sees both original & edited copy
# ------------------------------------------------------------------------------
GET {{host}}/api/images/patients/{{patient_fhir_id}}
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 200
[Asserts]
header "Content-Type" contains "application/json"
jsonpath "$[*].id" contains "{{original_image_id}}"
jsonpath "$[*].id" contains "{{edited_image_id}}"

# ------------------------------------------------------------------------------
# 8. Patient downloads their own original image binary (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/images/{{original_image_id}}/file
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 200
[Asserts]
header "Content-Type" == "image/png"
header "Content-Disposition" contains "sample.png"
bytes count == 70

# ------------------------------------------------------------------------------
# 9. Doctor downloads the edited image binary (200)
# ------------------------------------------------------------------------------
GET {{host}}/api/images/{{edited_image_id}}/file
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
HTTP 200
[Asserts]
header "Content-Type" == "image/png"
bytes count == 70

# ------------------------------------------------------------------------------
# 10. Patient cannot list another patient's images (403)
# ------------------------------------------------------------------------------
GET {{host}}/api/images/patients/unauthorized-other-patient
X-User-Id: {{patient_id}}
X-User-Role: PATIENT
X-User-FhirId: {{patient_fhir_id}}
X-User-Name: {{patient_first_name}} {{patient_last_name}}
HTTP 403

# ------------------------------------------------------------------------------
# 11. Doctor cannot link originalImageId to a different patient (400)
# ------------------------------------------------------------------------------
POST {{host}}/api/images/patients/other-patient-fhir-id
X-User-Id: {{doctor_id}}
X-User-Role: DOCTOR
X-User-FhirId: {{doctor_fhir_id}}
X-User-Name: {{doctor_first_name}} {{doctor_last_name}}
[Multipart]
file: file,fixtures/sample.png; image/png
originalImageId: {{original_image_id}}
HTTP 400
