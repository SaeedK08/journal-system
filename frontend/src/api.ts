export interface User {
  id: string;
  firstName: string;
  lastName: string;
  role: string;
  fhirId: string | null;
}

export interface ClinicalIdentity {
  fhirId: string;
  firstName: string;
  lastName: string;
  role: string;
}

export interface SignupRequest {
  fhirId: string;
  firstName: string;
  lastName: string;
  role: string;
  email: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface PatientDetails {
  id: string;
  firstName: string;
  lastName: string;
  personnummer: string;
  gender: string;
  birthDate: string;
  phone: string;
  address: string;
  maritalStatus: string;
  language: string;
}

export interface Condition {
  id: string;
  code: string;
  display: string;
  clinicalStatus: string;
  date: string;
  endDate: string;
  note?: string;
  authorId: string;
  authorName: string;
}

export interface CreateConditionRequest {
  diagnosis: string;
  note?: string;
}

export interface CreateNoteRequest {
  text: string;
}

export interface Observation {
  id: string;
  code: string;
  category: string;
  display: string;
  value: string;
  note: string;
  date: string;
  authorId: string;
  authorName: string;
}

export interface Encounter {
  id: string;
  type: string;
  classCode: string;
  reason: string;
  periodStart: string;
  periodEnd: string;
  practitionerId: string;
  practitionerName: string;
  patientId: string;
  patientName: string;
  organizationName: string;
}

export interface PatientJournal {
  conditions: Condition[];
  encounters: Encounter[];
  observations: Observation[];
}

export function getStoredUser(): User | null {
  const data = localStorage.getItem('currentUser');
  return data ? JSON.parse(data) : null;
}

export function setStoredUser(user: User | null) {
  if (user) {
    localStorage.setItem('currentUser', JSON.stringify(user));
  } else {
    localStorage.removeItem('currentUser');
  }
}

export async function apiFetch(url: string, options: RequestInit = {}) {
  const headers = new Headers(options.headers || {});
  const user = getStoredUser();

  if (user) {
    headers.set('X-User-Id', user.id);
    headers.set('X-User-Role', user.role);
    if (user.fhirId) {
      headers.set('X-User-FhirId', user.fhirId);
    }
    const fullName = `${user.firstName || ''} ${user.lastName || ''}`.trim();
    if (fullName) {
      headers.set('X-User-Name', fullName);
    }
  }

  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  return fetch(url, { ...options, headers });
}

export async function lookupIdentity(identifier: string): Promise<ClinicalIdentity> {
  const res = await apiFetch(`/api/clinical/lookup?identifier=${encodeURIComponent(identifier)}`);
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data.message || 'Identity lookup failed');
  }
  return data;
}

export async function signup(req: SignupRequest): Promise<User> {
  const res = await apiFetch('/api/auth/signup', {
    method: 'POST',
    body: JSON.stringify(req),
  });
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data.message || 'Signup failed');
  }
  return data;
}

export async function login(req: LoginRequest): Promise<User> {
  const res = await apiFetch('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify(req),
  });
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data.message || 'Login failed');
  }
  return data;
}

export async function getPatientDetails(patientFhirId: string): Promise<PatientDetails> {
  const res = await apiFetch(`/api/clinical/patients/${encodeURIComponent(patientFhirId)}`);
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data.message || 'Failed to fetch patient details');
  }
  return data;
}

export async function getPatientJournal(patientFhirId: string): Promise<PatientJournal> {
  const res = await apiFetch(`/api/clinical/patients/${encodeURIComponent(patientFhirId)}/journal`);
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Failed to fetch patient journal (HTTP ${res.status})`);
  }
  return res.json();
}

export async function createCondition(patientFhirId: string, req: CreateConditionRequest): Promise<Condition> {
  const res = await apiFetch(`/api/clinical/patients/${encodeURIComponent(patientFhirId)}/conditions`, {
    method: 'POST',
    body: JSON.stringify(req),
  });
  if (!res.ok) {
    const errorData = await res.json().catch(() => ({}));
    throw new Error(errorData.message || `Kunde inte fastställa diagnos (HTTP ${res.status})`);
  }
  return res.json();
}

export async function createNote(patientFhirId: string, req: CreateNoteRequest): Promise<Observation> {
  const res = await apiFetch(`/api/clinical/patients/${encodeURIComponent(patientFhirId)}/notes`, {
    method: 'POST',
    body: JSON.stringify(req),
  });
  if (!res.ok) {
    const errorData = await res.json().catch(() => ({}));
    throw new Error(errorData.message || `Kunde inte skapa anteckning (HTTP ${res.status})`);
  }
  return res.json();
}

export interface MessageResponse {
  id: string;
  conversationId: string;
  senderId: string;
  senderName: string;
  recipientId: string;
  recipientName: string;
  subject: string;
  content: string;
  sentAt: string;
}

export interface SendMessageRequest {
  recipientId: string;
  subject: string;
  content: string;
}

export interface ReplyRequest {
  content: string;
}

export interface Recipient {
  id: string;
  firstName: string;
  lastName: string;
  role: string;
}

export async function getInbox(): Promise<MessageResponse[]> {
  const res = await apiFetch('/api/messages/inbox');
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta inkorg (HTTP ${res.status})`);
  }
  return res.json();
}

export async function getSent(): Promise<MessageResponse[]> {
  const res = await apiFetch('/api/messages/sent');
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta skickade meddelanden (HTTP ${res.status})`);
  }
  return res.json();
}

export async function getConversation(conversationId: string): Promise<MessageResponse[]> {
  const res = await apiFetch(`/api/messages/conversations/${encodeURIComponent(conversationId)}`);
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta konversation (HTTP ${res.status})`);
  }
  return res.json();
}

export async function getRecipients(): Promise<Recipient[]> {
  const res = await apiFetch('/api/messages/recipients');
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta mottagare (HTTP ${res.status})`);
  }
  return res.json();
}

export async function sendMessage(req: SendMessageRequest): Promise<MessageResponse> {
  const res = await apiFetch('/api/messages', {
    method: 'POST',
    body: JSON.stringify(req),
  });
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte skicka meddelande (HTTP ${res.status})`);
  }
  return res.json();
}

export async function replyMessage(messageId: string, req: ReplyRequest): Promise<MessageResponse> {
  const res = await apiFetch(`/api/messages/${encodeURIComponent(messageId)}/reply`, {
    method: 'POST',
    body: JSON.stringify(req),
  });
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte skicka svar (HTTP ${res.status})`);
  }
  return res.json();
}

export interface ImageMetadata {
  id: string;
  patientFhirId: string;
  uploadedByUserId: string;
  uploadedByName: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  originalImageId: string | null;
  createdAt: string;
}

export async function listPatientImages(patientFhirId: string): Promise<ImageMetadata[]> {
  const res = await apiFetch(`/api/images/patients/${encodeURIComponent(patientFhirId)}`);
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta bilder (HTTP ${res.status})`);
  }
  return res.json();
}

export async function uploadPatientImage(
  patientFhirId: string,
  file: File,
  originalImageId?: string,
): Promise<ImageMetadata> {
  const formData = new FormData();
  formData.append('file', file);
  if (originalImageId) {
    formData.append('originalImageId', originalImageId);
  }

  const res = await apiFetch(`/api/images/patients/${encodeURIComponent(patientFhirId)}`, {
    method: 'POST',
    body: formData,
  });
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte ladda upp bild (HTTP ${res.status})`);
  }
  return res.json();
}

const imageBlobUrlCache = new Map<string, string>();

export function clearImageBlobCache(): void {
  for (const url of imageBlobUrlCache.values()) {
    URL.revokeObjectURL(url);
  }
  imageBlobUrlCache.clear();
}

export async function fetchImageBlobUrl(imageId: string): Promise<string> {
  const cached = imageBlobUrlCache.get(imageId);
  if (cached) {
    return cached;
  }

  const res = await apiFetch(`/api/images/${encodeURIComponent(imageId)}/file`);
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta bildfil (HTTP ${res.status})`);
  }
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  imageBlobUrlCache.set(imageId, url);
  return url;
}

export interface PatientSummary {
  id: string;
  firstName: string;
  lastName: string;
  personnummer: string;
  gender: string;
  birthDate: string;
}

export interface PractitionerSummary {
  id: string;
  firstName: string;
  lastName: string;
  gender: string;
}

export interface SearchEncounterSummary {
  id: string;
  status: string;
  classCode: string;
  type: string;
  reason: string;
  periodStart: string;
  periodEnd: string;
  patientId: string;
  patientName: string;
  organizationName: string;
}

export async function searchPatients(
  name?: string,
  condition?: string,
): Promise<PatientSummary[]> {
  const params = new URLSearchParams();
  if (name && name.trim()) params.set('name', name.trim());
  if (condition && condition.trim()) params.set('condition', condition.trim());

  const res = await apiFetch(`/api/search/patients?${params.toString()}`);
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte söka patienter (HTTP ${res.status})`);
  }
  return res.json();
}

export async function searchPractitioners(name: string): Promise<PractitionerSummary[]> {
  const params = new URLSearchParams({ name: name.trim() });
  const res = await apiFetch(`/api/search/practitioners?${params.toString()}`);
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte söka läkare (HTTP ${res.status})`);
  }
  return res.json();
}

export async function getPractitionerPatients(
  practitionerFhirId: string,
): Promise<PatientSummary[]> {
  const res = await apiFetch(
    `/api/search/practitioners/${encodeURIComponent(practitionerFhirId)}/patients`,
  );
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta läkarens patienter (HTTP ${res.status})`);
  }
  return res.json();
}

export async function getPractitionerEncounters(
  practitionerFhirId: string,
  date?: string,
): Promise<SearchEncounterSummary[]> {
  const query = date && date.trim() ? `?date=${encodeURIComponent(date.trim())}` : '';
  const res = await apiFetch(
    `/api/search/practitioners/${encodeURIComponent(practitionerFhirId)}/encounters${query}`,
  );
  if (!res.ok) {
    const data = await res.json().catch(() => ({}));
    throw new Error(data.message || `Kunde inte hämta vårdbesök (HTTP ${res.status})`);
  }
  return res.json();
}
