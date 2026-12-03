import React, { useRef, useState } from 'react';
import {
  fetchImageBlobUrl,
  uploadPatientImage,
  type ImageMetadata,
} from './api';
import { ImageEditorModal } from './ImageEditorModal';

const MAX_SIZE_BYTES = 10 * 1024 * 1024;
const ALLOWED_TYPES = ['image/png', 'image/jpeg', 'image/webp'];

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function formatDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString('sv-SE', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

function ImageCard({
  image,
  patientFhirId,
  canEdit,
  onImageUploaded,
}: {
  image: ImageMetadata;
  patientFhirId: string;
  canEdit: boolean;
  onImageUploaded: (created: ImageMetadata) => void;
}) {
  const [blobUrl, setBlobUrl] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [mode, setMode] = useState<'closed' | 'view' | 'edit'>('closed');

  const openInMode = async (targetMode: 'view' | 'edit') => {
    setLoadError(null);
    setLoading(true);
    try {
      const url = await fetchImageBlobUrl(image.id);
      setBlobUrl(url);
      setMode(targetMode);
    } catch (err: unknown) {
      setLoadError(err instanceof Error ? err.message : 'Kunde inte visa bild');
    } finally {
      setLoading(false);
    }
  };

  return (
    <>
      <div className="image-card">
        <div className="image-card-body">
          <div className="card-top-row" style={{ marginBottom: 4 }}>
            <h4 className="card-title" style={{ wordBreak: 'break-word' }}>
              🖼️ {image.fileName}
            </h4>
            <span
              className={`status-badge ${
                image.originalImageId ? 'status-edited' : 'status-active'
              }`}
            >
              {image.originalImageId ? 'Redigerad' : 'Original'}
            </span>
          </div>
          <div className="image-card-meta">
            <span><strong>Uppladdad av:</strong> {image.uploadedByName}</span>
            <span><strong>Datum:</strong> {formatDateTime(image.createdAt)}</span>
            <span><strong>Storlek:</strong> {formatSize(image.sizeBytes)}</span>
          </div>
          {loadError && (
            <div className="error-banner" style={{ marginTop: 10, marginBottom: 0 }}>
              ⚠️ {loadError}
            </div>
          )}
          <div style={{ marginTop: 12, display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn-back"
              onClick={() => openInMode('view')}
              disabled={loading}
            >
              {loading ? 'Hämtar bild...' : 'Visa bild'}
            </button>
            {canEdit && (
              <button
                type="button"
                className="btn-back"
                onClick={() => openInMode('edit')}
                disabled={loading}
              >
                ✏️ Redigera
              </button>
            )}
          </div>
        </div>
      </div>

      {mode === 'view' && blobUrl && (
        <div className="image-lightbox" onClick={() => setMode('closed')}>
          <div className="image-lightbox-content" onClick={(e) => e.stopPropagation()}>
            <div className="image-lightbox-header">
              <strong>{image.fileName}</strong>
              <div style={{ display: 'flex', gap: 8 }}>
                {canEdit && (
                  <button
                    type="button"
                    className="btn-back"
                    onClick={() => setMode('edit')}
                  >
                    ✏️ Redigera
                  </button>
                )}
                <button
                  type="button"
                  className="btn-back"
                  onClick={() => setMode('closed')}
                >
                  Stäng
                </button>
              </div>
            </div>
            <img src={blobUrl} alt={image.fileName} className="image-lightbox-img" />
          </div>
        </div>
      )}

      {mode === 'edit' && blobUrl && (
        <ImageEditorModal
          image={image}
          blobUrl={blobUrl}
          patientFhirId={patientFhirId}
          onSaved={onImageUploaded}
          onClose={() => setMode('closed')}
        />
      )}
    </>
  );
}

export function PatientImagesSection({
  patientFhirId,
  canUpload,
  images,
  onImageUploaded,
}: {
  patientFhirId: string;
  canUpload: boolean;
  images: ImageMetadata[];
  onImageUploaded: (image: ImageMetadata) => void;
}) {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [uploadSuccess, setUploadSuccess] = useState<string | null>(null);

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    setUploadError(null);
    setUploadSuccess(null);
    const file = e.target.files?.[0] ?? null;
    if (!file) {
      setSelectedFile(null);
      return;
    }
    if (!ALLOWED_TYPES.includes(file.type)) {
      setUploadError('Endast PNG, JPEG eller WebP stöds.');
      setSelectedFile(null);
      return;
    }
    if (file.size > MAX_SIZE_BYTES) {
      setUploadError('Filen får vara högst 10 MB.');
      setSelectedFile(null);
      return;
    }
    setSelectedFile(file);
  };

  const handleUpload = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedFile) {
      setUploadError('Välj en bildfil först.');
      return;
    }

    setUploading(true);
    setUploadError(null);
    setUploadSuccess(null);

    try {
      const created = await uploadPatientImage(patientFhirId, selectedFile);
      onImageUploaded(created);
      setSelectedFile(null);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
      setUploadSuccess(`Bilden "${created.fileName}" laddades upp.`);
    } catch (err: unknown) {
      setUploadError(err instanceof Error ? err.message : 'Uppladdning misslyckades.');
    } finally {
      setUploading(false);
    }
  };

  return (
    <div>
      {canUpload && (
        <form onSubmit={handleUpload} className="image-upload-bar">
          <div className="image-upload-row">
            <input
              ref={fileInputRef}
              type="file"
              accept="image/png,image/jpeg,image/webp"
              onChange={handleFileChange}
              disabled={uploading}
              className="form-control"
              style={{ flex: 1 }}
            />
            <button
              type="submit"
              className="btn-action"
              disabled={uploading || !selectedFile}
              style={{ whiteSpace: 'nowrap' }}
            >
              {uploading ? 'Laddar upp...' : 'Ladda upp bild'}
            </button>
          </div>
          {uploadError && (
            <div className="error-banner" style={{ marginTop: 12, marginBottom: 0 }}>
              ⚠️ {uploadError}
            </div>
          )}
          {uploadSuccess && (
            <div
              className="success-banner"
              style={{
                marginTop: 12,
                marginBottom: 0,
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 12,
              }}
            >
              <span>✓ {uploadSuccess}</span>
              <button
                type="button"
                aria-label="Stäng"
                onClick={() => setUploadSuccess(null)}
                style={{
                  background: 'transparent',
                  border: 'none',
                  color: 'inherit',
                  fontSize: 16,
                  lineHeight: 1,
                  cursor: 'pointer',
                  padding: '0 4px',
                }}
              >
                ×
              </button>
            </div>
          )}
        </form>
      )}

      {images.length === 0 ? (
        <div className="empty-state">Inga uppladdade bilder för denna patient.</div>
      ) : (
        <div className="image-grid">
          {images.map((img) => (
            <ImageCard
              key={img.id}
              image={img}
              patientFhirId={patientFhirId}
              canEdit={canUpload}
              onImageUploaded={onImageUploaded}
            />
          ))}
        </div>
      )}
    </div>
  );
}
