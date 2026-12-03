import { Hono } from 'hono';
import { bodyLimit } from 'hono/body-limit';
import type { AppEnv } from './middleware/auth.js';
import { ImageService, MAX_FILE_SIZE_BYTES } from './service.js';
import { badRequest } from './errors.js';

const MULTIPART_OVERHEAD_BYTES = 64 * 1024; // Allow small headroom for multipart boundaries/headers

export function createImageRoutes(service: ImageService): Hono<AppEnv> {
  const routes = new Hono<AppEnv>();

  routes.post(
    '/patients/:patientFhirId',
    bodyLimit({
      maxSize: MAX_FILE_SIZE_BYTES + MULTIPART_OVERHEAD_BYTES,
      onError: (c) => c.json({ message: 'File exceeds maximum allowed size of 10MB' }, 413),
    }),
    async (c) => {
      const currentUser = c.get('currentUser');
      const patientFhirId = c.req.param('patientFhirId');

      let body: Record<string, string | File>;
      try {
        body = await c.req.parseBody();
      } catch {
        throw badRequest('Invalid multipart/form-data request body');
      }

      const rawFile = body['file'];
      const file = rawFile instanceof File ? rawFile : undefined;
      const rawOriginalId = body['originalImageId'];
      const originalImageId = typeof rawOriginalId === 'string' ? rawOriginalId : undefined;

      const metadata = await service.uploadImage(currentUser, patientFhirId, file, originalImageId);
      return c.json(metadata, 201);
    },
  );

  routes.get('/patients/:patientFhirId', async (c) => {
    const currentUser = c.get('currentUser');
    const patientFhirId = c.req.param('patientFhirId');
    const images = await service.listPatientImages(currentUser, patientFhirId);
    return c.json(images, 200);
  });

  routes.get('/:id/file', async (c) => {
    const currentUser = c.get('currentUser');
    const imageId = c.req.param('id');
    const record = await service.getImageFile(currentUser, imageId);

    const safeFileName = record.fileName.replace(/[\r\n"\\]/g, '_');

    return new Response(new Uint8Array(record.data), {
      status: 200,
      headers: {
        'Content-Type': record.mimeType,
        'Content-Disposition': `inline; filename="${safeFileName}"`,
        'Content-Length': String(record.data.byteLength),
      },
    });
  });

  return routes;
}
