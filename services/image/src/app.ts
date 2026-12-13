import { Hono } from 'hono';
import { createAuthMiddleware, type AppEnv, type TokenVerifier } from './middleware/auth.js';
import type { ImageRepository } from './repository.js';
import { ImageService } from './service.js';
import { createImageRoutes } from './routes.js';
import { HttpError } from './errors.js';

export function createApp(
  repository: ImageRepository,
  tokenVerifier?: TokenVerifier,
): Hono<AppEnv> {
  const app = new Hono<AppEnv>();
  const service = new ImageService(repository);

  app.use('/api/*', createAuthMiddleware(tokenVerifier));

  app.get('/api/ping', (c) => c.text('pong', 200));
  app.route('/api/images', createImageRoutes(service));

  app.onError((err, c) => {
    if (err instanceof HttpError) {
      return c.json({ message: err.message }, err.status);
    }
    console.error('Unhandled error:', err);
    return c.json({ message: 'Internal server error' }, 500);
  });

  return app;
}
