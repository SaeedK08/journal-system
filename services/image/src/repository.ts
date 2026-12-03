import type { Pool, RowDataPacket } from 'mysql2/promise';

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

export interface ImageFileRecord {
  id: string;
  patientFhirId: string;
  fileName: string;
  mimeType: string;
  data: Buffer;
}

export interface ImageOwnerRecord {
  id: string;
  patientFhirId: string;
}

export interface InsertImageInput {
  id: string;
  patientFhirId: string;
  uploadedByUserId: string;
  uploadedByName: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  originalImageId: string | null;
  data: Buffer;
  createdAt: Date;
}

export interface ImageRepository {
  insert(input: InsertImageInput): Promise<ImageMetadata>;
  findByPatientFhirId(patientFhirId: string): Promise<ImageMetadata[]>;
  findFileById(id: string): Promise<ImageFileRecord | null>;
  findOwnerById(id: string): Promise<ImageOwnerRecord | null>;
}

interface ImageMetadataRow extends RowDataPacket {
  id: string;
  patient_fhir_id: string;
  uploaded_by_user_id: string;
  uploaded_by_name: string;
  file_name: string;
  mime_type: string;
  size_bytes: number;
  original_image_id: string | null;
  created_at: Date;
}

interface ImageFileRow extends RowDataPacket {
  id: string;
  patient_fhir_id: string;
  file_name: string;
  mime_type: string;
  image_data: Buffer;
}

interface ImageOwnerRow extends RowDataPacket {
  id: string;
  patient_fhir_id: string;
}

const METADATA_COLUMNS = `
  id,
  patient_fhir_id,
  uploaded_by_user_id,
  uploaded_by_name,
  file_name,
  mime_type,
  size_bytes,
  original_image_id,
  created_at
`;

function mapMetadataRow(row: ImageMetadataRow): ImageMetadata {
  return {
    id: row.id,
    patientFhirId: row.patient_fhir_id,
    uploadedByUserId: row.uploaded_by_user_id,
    uploadedByName: row.uploaded_by_name,
    fileName: row.file_name,
    mimeType: row.mime_type,
    sizeBytes: Number(row.size_bytes),
    originalImageId: row.original_image_id,
    createdAt: row.created_at instanceof Date ? row.created_at.toISOString() : String(row.created_at),
  };
}

export class MySqlImageRepository implements ImageRepository {
  constructor(private readonly pool: Pool) {}

  async insert(input: InsertImageInput): Promise<ImageMetadata> {
    await this.pool.execute(
      `INSERT INTO images (
        id,
        patient_fhir_id,
        uploaded_by_user_id,
        uploaded_by_name,
        file_name,
        mime_type,
        size_bytes,
        original_image_id,
        image_data,
        created_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      [
        input.id,
        input.patientFhirId,
        input.uploadedByUserId,
        input.uploadedByName,
        input.fileName,
        input.mimeType,
        input.sizeBytes,
        input.originalImageId,
        input.data,
        input.createdAt,
      ],
    );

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
    const [rows] = await this.pool.execute<ImageMetadataRow[]>(
      `SELECT ${METADATA_COLUMNS}
       FROM images
       WHERE patient_fhir_id = ?
       ORDER BY created_at DESC`,
      [patientFhirId],
    );

    return rows.map(mapMetadataRow);
  }

  async findFileById(id: string): Promise<ImageFileRecord | null> {
    const [rows] = await this.pool.execute<ImageFileRow[]>(
      `SELECT id, patient_fhir_id, file_name, mime_type, image_data
       FROM images
       WHERE id = ?`,
      [id],
    );

    if (rows.length === 0) {
      return null;
    }

    const row = rows[0];
    return {
      id: row.id,
      patientFhirId: row.patient_fhir_id,
      fileName: row.file_name,
      mimeType: row.mime_type,
      data: row.image_data,
    };
  }

  async findOwnerById(id: string): Promise<ImageOwnerRecord | null> {
    const [rows] = await this.pool.execute<ImageOwnerRow[]>(
      `SELECT id, patient_fhir_id
       FROM images
       WHERE id = ?`,
      [id],
    );

    if (rows.length === 0) {
      return null;
    }

    return {
      id: rows[0].id,
      patientFhirId: rows[0].patient_fhir_id,
    };
  }
}
