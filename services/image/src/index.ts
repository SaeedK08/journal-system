import { serve } from '@hono/node-server';
import { createDbPool, initDb } from './db.js';
import { MySqlImageRepository } from './repository.js';
import { createApp } from './app.js';

const port = Number(process.env.PORT ?? 8084);

async function start(): Promise<void> {
  const pool = createDbPool();
  await initDb(pool);

  const repository = new MySqlImageRepository(pool);
  const app = createApp(repository);

  const server = serve({ fetch: app.fetch, port }, (info) => {
    console.log(`image-service listening on http://localhost:${info.port}`);
  });

  const shutdown = () => {
    server.close(() => {
      pool.end().finally(() => process.exit(0));
    });
  };

  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}

start().catch((err) => {
  console.error('Failed to start image-service:', err);
  process.exit(1);
});
