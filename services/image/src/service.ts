import { randomUUID } from 'node:crypto';
import type { CurrentUser } from './middleware/auth.js';
import type { ImageFileRecord, ImageMetadata, ImageRepository } from './repository.js';
import { badRequest, forbidden, notFound, payloadTooLarge } from './errors.js';

export const MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024; // 10 MB
export const ALLOWED_MIME_TYPES = new Set(['image/png', 'image/jpeg', 'image/webp']);
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function assertCanWrite(currentUser: CurrentUser): void {
  if (currentUser.role !== 'DOCTOR' && currentUser.role !== 'STAFF') {
    throw forbidden('Only clinical staff can upload images');
  }
}

function assertCanAccessPatient(currentUser: CurrentUser, patientFhirId: string): void {
  if (currentUser.role === 'PATIENT' && currentUser.fhirId !== patientFhirId) {
    throw forbidden("Not authorized to access other patients' images");
  }
}

export class ImageService {
  constructor(private readonly repository: ImageRepository) {}

  async uploadImage(
    currentUser: CurrentUser,
    patientFhirId: string,
    file: File | undefined,
    originalImageId?: string,
  ): Promise<ImageMetadata> {
    assertCanWrite(currentUser);

    const trimmedPatientId = patientFhirId.trim();
    if (!trimmedPatientId) {
      throw badRequest('patientFhirId is required');
    }

    if (!file) {
      throw badRequest('Image file is required');
    }

    const fileName = file.name.trim();
    if (!fileName) {
      throw badRequest('File name is required');
    }

    if (!ALLOWED_MIME_TYPES.has(file.type)) {
      throw badRequest('Unsupported image type. Allowed types: image/png, image/jpeg, image/webp');
    }

    if (file.size === 0) {
      throw badRequest('Image file cannot be empty');
    }

    if (file.size > MAX_FILE_SIZE_BYTES) {
      throw payloadTooLarge('File exceeds maximum allowed size of 10MB');
    }

    let resolvedOriginalId: string | null = null;
    if (originalImageId !== undefined && originalImageId.trim() !== '') {
      const candidateId = originalImageId.trim();
      if (!UUID_REGEX.test(candidateId)) {
        throw badRequest('Invalid originalImageId format');
      }

      const original = await this.repository.findOwnerById(candidateId);
      if (!original) {
        throw notFound('Original image not found');
      }
      if (original.patientFhirId !== trimmedPatientId) {
        throw badRequest('Original image does not belong to this patient');
      }
      resolvedOriginalId = candidateId;
    }

    const data = Buffer.from(await file.arrayBuffer());
    if (data.length === 0) {
      throw badRequest('Image file cannot be empty');
    }
    if (data.length > MAX_FILE_SIZE_BYTES) {
      throw payloadTooLarge('File exceeds maximum allowed size of 10MB');
    }

    return this.repository.insert({
      id: randomUUID(),
      patientFhirId: trimmedPatientId,
      uploadedByUserId: currentUser.id,
      uploadedByName: currentUser.fullName,
      fileName,
      mimeType: file.type,
      sizeBytes: data.length,
      originalImageId: resolvedOriginalId,
      data,
      createdAt: new Date(),
    });
  }

  async listPatientImages(
    currentUser: CurrentUser,
    patientFhirId: string,
  ): Promise<ImageMetadata[]> {
    assertCanAccessPatient(currentUser, patientFhirId);
    return this.repository.findByPatientFhirId(patientFhirId);
  }

  async getImageFile(currentUser: CurrentUser, imageId: string): Promise<ImageFileRecord> {
    if (!UUID_REGEX.test(imageId)) {
      throw notFound('Image not found');
    }

    if (currentUser.role === 'PATIENT') {
      const owner = await this.repository.findOwnerById(imageId);
      if (!owner) {
        throw notFound('Image not found');
      }
      assertCanAccessPatient(currentUser, owner.patientFhirId);
    }

    const record = await this.repository.findFileById(imageId);
    if (!record) {
      throw notFound('Image not found');
    }

    return record;
  }
}
