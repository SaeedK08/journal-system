import { describe, it, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { createApp } from './app.js';
import type { TokenVerifier } from './middleware/auth.js';
import { MAX_FILE_SIZE_BYTES } from './service.js';
import type {
  ImageFileRecord,
  ImageMetadata,
  ImageOwnerRecord,
  ImageRepository,
  InsertImageInput,
} from './repository.js';

class InMemoryImageRepository implements ImageRepository {
  private readonly records = new Map<string, InsertImageInput>();

  async insert(input: InsertImageInput): Promise<ImageMetadata> {
    this.records.set(input.id, input);
    return {
      id: input.id,
      patientFhirId: input.patientFhirId,
      uploadedByUserId: input.uploadedByUserId,
      uploadedByName: input.uploadedByName,
      fileName: input.fileName,
      mimeType: input.mimeType,
      sizeBytes: input.sizeBytes,
      originalImageId: input.originalImageId,
      createdAt: input.createdAt.toISOString(),
    };
  }

  async findByPatientFhirId(patientFhirId: string): Promise<ImageMetadata[]> {
    return Array.from(this.records.values())
      .filter((r) => r.patientFhirId === patientFhirId)
      .sort((a, b) => b.createdAt.getTime() - a.createdAt.getTime())
      .map((r) => ({
        id: r.id,
        patientFhirId: r.patientFhirId,
        uploadedByUserId: r.uploadedByUserId,
        uploadedByName: r.uploadedByName,
        fileName: r.fileName,
        mimeType: r.mimeType,
        sizeBytes: r.sizeBytes,
        originalImageId: r.originalImageId,
        createdAt: r.createdAt.toISOString(),
      }));
  }

  async findFileById(id: string): Promise<ImageFileRecord | null> {
    const r = this.records.get(id);
    if (!r) return null;
    return {
      id: r.id,
      patientFhirId: r.patientFhirId,
      fileName: r.fileName,
      mimeType: r.mimeType,
      data: r.data,
    };
  }

  async findOwnerById(id: string): Promise<ImageOwnerRecord | null> {
    const r = this.records.get(id);
    if (!r) return null;
    return { id: r.id, patientFhirId: r.patientFhirId };
  }
}

const TEST_TOKENS: Record<string, Record<string, unknown>> = {
  'doctor-token': {
    sub: '11111111-1111-1111-1111-111111111111',
    realm_access: { roles: ['default-roles-journal', 'DOCTOR'] },
    fhirId: 'practitioner-1',
    name: 'Dr. Gregory House',
  },
  'staff-token': {
    sub: '22222222-2222-2222-2222-222222222222',
    realm_access: { roles: ['offline_access', 'STAFF'] },
    fhirId: 'practitioner-2',
    name: 'Nurse Joy',
  },
  'patient-a-token': {
    sub: '33333333-3333-3333-3333-333333333333',
    realm_access: { roles: ['PATIENT'] },
    fhirId: 'patient-a',
    name: 'Alice Patient',
  },
  'patient-b-token': {
    sub: '44444444-4444-4444-4444-444444444444',
    realm_access: { roles: ['PATIENT'] },
    fhirId: 'patient-b',
    name: 'Bob Patient',
  },
  'blank-name-token': {
    sub: '11111111-1111-1111-1111-111111111111',
    realm_access: { roles: ['DOCTOR'] },
    fhirId: 'practitioner-1',
    name: '   ',
  },
  'bad-uuid-token': {
    sub: 'not-a-uuid',
    realm_access: { roles: ['DOCTOR'] },
    fhirId: 'practitioner-1',
    name: 'Dr. Gregory House',
  },
  'bad-role-token': {
    sub: '11111111-1111-1111-1111-111111111111',
    realm_access: { roles: ['ADMIN'] },
    fhirId: 'practitioner-1',
    name: 'Dr. Gregory House',
  },
};

const mockVerifier: TokenVerifier = async (token: string) => {
  const claims = TEST_TOKENS[token];
  if (!claims) {
    throw new Error('Invalid token');
  }
  return claims;
};

const DOCTOR_HEADERS = { Authorization: 'Bearer doctor-token' };
const STAFF_HEADERS = { Authorization: 'Bearer staff-token' };
const PATIENT_A_HEADERS = { Authorization: 'Bearer patient-a-token' };
const PATIENT_B_HEADERS = { Authorization: 'Bearer patient-b-token' };

const SAMPLE_PNG_BYTES = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

function makeUploadForm(
  file?: File,
  originalImageId?: string,
): FormData {
  const form = new FormData();
  if (file) {
    form.append('file', file);
  }
  if (originalImageId !== undefined) {
    form.append('originalImageId', originalImageId);
  }
  return form;
}

describe('image-service API', () => {
  let repo: InMemoryImageRepository;
  let app: ReturnType<typeof createApp>;

  beforeEach(() => {
    repo = new InMemoryImageRepository();
    app = createApp(repo, mockVerifier);
  });

  describe('Health & Auth', () => {
    it('allows GET /api/ping without auth headers', async () => {
      const res = await app.request('/api/ping');
      assert.equal(res.status, 200);
      assert.equal(await res.text(), 'pong');
    });

    it('returns 401 when Authorization header is missing', async () => {
      const res = await app.request('/api/images/patients/patient-a');
      assert.equal(res.status, 401);
    });

    it('returns 401 when Bearer token is invalid', async () => {
      const res = await app.request('/api/images/patients/patient-a', {
        headers: { Authorization: 'Bearer forged-token' },
      });
      assert.equal(res.status, 401);
    });

    it('returns 401 when token name claim is blank', async () => {
      const res = await app.request('/api/images/patients/patient-a', {
        headers: { Authorization: 'Bearer blank-name-token' },
      });
      assert.equal(res.status, 401);
    });

    it('returns 401 when token sub is not a valid UUID', async () => {
      const res = await app.request('/api/images/patients/patient-a', {
        headers: { Authorization: 'Bearer bad-uuid-token' },
      });
      assert.equal(res.status, 401);
    });

    it('returns 401 when token has no valid application role', async () => {
      const res = await app.request('/api/images/patients/patient-a', {
        headers: { Authorization: 'Bearer bad-role-token' },
      });
      assert.equal(res.status, 401);
    });
  });

  describe('POST /api/images/patients/:patientFhirId', () => {
    it('allows DOCTOR to upload an image and returns 201 metadata', async () => {
      const file = new File([SAMPLE_PNG_BYTES], 'knee-xray.png', { type: 'image/png' });
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(file),
      });

      assert.equal(res.status, 201);
      const body = (await res.json()) as ImageMetadata;
      assert.ok(body.id);
      assert.equal(body.patientFhirId, 'patient-a');
      assert.equal(body.uploadedByUserId, '11111111-1111-1111-1111-111111111111');
      assert.equal(body.uploadedByName, 'Dr. Gregory House');
      assert.equal(body.fileName, 'knee-xray.png');
      assert.equal(body.mimeType, 'image/png');
      assert.equal(body.sizeBytes, SAMPLE_PNG_BYTES.length);
      assert.equal(body.originalImageId, null);
      assert.ok(body.createdAt);
    });

    it('allows STAFF to upload a JPEG image', async () => {
      const file = new File([Buffer.from([0xff, 0xd8, 0xff])], 'scan.jpg', { type: 'image/jpeg' });
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: STAFF_HEADERS,
        body: makeUploadForm(file),
      });

      assert.equal(res.status, 201);
      const body = (await res.json()) as ImageMetadata;
      assert.equal(body.mimeType, 'image/jpeg');
    });

    it('forbids PATIENT from uploading images (403)', async () => {
      const file = new File([SAMPLE_PNG_BYTES], 'selfie.png', { type: 'image/png' });
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: PATIENT_A_HEADERS,
        body: makeUploadForm(file),
      });

      assert.equal(res.status, 403);
    });

    it('rejects missing file (400)', async () => {
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(),
      });

      assert.equal(res.status, 400);
    });

    it('rejects empty file (400)', async () => {
      const file = new File([], 'empty.png', { type: 'image/png' });
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(file),
      });

      assert.equal(res.status, 400);
    });

    it('rejects unsupported MIME type (400)', async () => {
      const file = new File(['hello'], 'notes.txt', { type: 'text/plain' });
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(file),
      });

      assert.equal(res.status, 400);
    });

    it('rejects file larger than 10MB (413)', async () => {
      const oversized = new Uint8Array(MAX_FILE_SIZE_BYTES + 1);
      const file = new File([oversized], 'huge.png', { type: 'image/png' });
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(file),
      });

      assert.equal(res.status, 413);
    });

    it('links an edited image to an existing original image of the same patient', async () => {
      const origRes = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(new File([SAMPLE_PNG_BYTES], 'original.png', { type: 'image/png' })),
      });
      const original = (await origRes.json()) as ImageMetadata;

      const editRes = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(
          new File([SAMPLE_PNG_BYTES], 'annotated.png', { type: 'image/png' }),
          original.id,
        ),
      });

      assert.equal(editRes.status, 201);
      const edited = (await editRes.json()) as ImageMetadata;
      assert.equal(edited.originalImageId, original.id);
    });

    it('returns 404 when originalImageId does not exist', async () => {
      const res = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(
          new File([SAMPLE_PNG_BYTES], 'annotated.png', { type: 'image/png' }),
          'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
        ),
      });

      assert.equal(res.status, 404);
    });

    it('returns 400 when originalImageId belongs to a different patient', async () => {
      const origRes = await app.request('/api/images/patients/patient-b', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(new File([SAMPLE_PNG_BYTES], 'other.png', { type: 'image/png' })),
      });
      const otherOriginal = (await origRes.json()) as ImageMetadata;

      const editRes = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(
          new File([SAMPLE_PNG_BYTES], 'annotated.png', { type: 'image/png' }),
          otherOriginal.id,
        ),
      });

      assert.equal(editRes.status, 400);
    });
  });

  describe('GET /api/images/patients/:patientFhirId & GET /api/images/:id/file', () => {
    it('allows DOCTOR and owning PATIENT to list and download images, but forbids other PATIENT', async () => {
      const uploadRes = await app.request('/api/images/patients/patient-a', {
        method: 'POST',
        headers: DOCTOR_HEADERS,
        body: makeUploadForm(new File([SAMPLE_PNG_BYTES], 'chest.png', { type: 'image/png' })),
      });
      const uploaded = (await uploadRes.json()) as ImageMetadata;

      // Doctor lists
      const docList = await app.request('/api/images/patients/patient-a', {
        headers: DOCTOR_HEADERS,
      });
      assert.equal(docList.status, 200);
      const docItems = (await docList.json()) as ImageMetadata[];
      assert.equal(docItems.length, 1);
      assert.equal(docItems[0].id, uploaded.id);

      // Owning patient lists
      const patList = await app.request('/api/images/patients/patient-a', {
        headers: PATIENT_A_HEADERS,
      });
      assert.equal(patList.status, 200);
      assert.equal(((await patList.json()) as ImageMetadata[]).length, 1);

      // Other patient cannot list (403)
      const otherList = await app.request('/api/images/patients/patient-a', {
        headers: PATIENT_B_HEADERS,
      });
      assert.equal(otherList.status, 403);

      // Owning patient downloads binary
      const patFile = await app.request(`/api/images/${uploaded.id}/file`, {
        headers: PATIENT_A_HEADERS,
      });
      assert.equal(patFile.status, 200);
      assert.equal(patFile.headers.get('content-type'), 'image/png');
      assert.equal(
        patFile.headers.get('content-disposition'),
        'inline; filename="chest.png"',
      );
      const bytes = Buffer.from(await patFile.arrayBuffer());
      assert.deepEqual(bytes, SAMPLE_PNG_BYTES);

      // Other patient cannot download (403)
      const otherFile = await app.request(`/api/images/${uploaded.id}/file`, {
        headers: PATIENT_B_HEADERS,
      });
      assert.equal(otherFile.status, 403);

      // Unknown image returns 404
      const missingFile = await app.request(
        '/api/images/99999999-9999-9999-9999-999999999999/file',
        { headers: DOCTOR_HEADERS },
      );
      assert.equal(missingFile.status, 404);
    });
  });
});
