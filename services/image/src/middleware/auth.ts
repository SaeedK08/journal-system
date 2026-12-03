import type { MiddlewareHandler } from 'hono';

export type Role = 'PATIENT' | 'STAFF' | 'DOCTOR';

export interface CurrentUser {
  id: string;
  role: Role;
  fhirId: string;
  fullName: string;
}

export type AppEnv = {
  Variables: {
    currentUser: CurrentUser;
  };
};

const OPEN_PATHS = new Set(['/api/ping']);
const VALID_ROLES = new Set<string>(['PATIENT', 'STAFF', 'DOCTOR']);
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export const authMiddleware: MiddlewareHandler<AppEnv> = async (c, next) => {
  if (c.req.method === 'OPTIONS' || OPEN_PATHS.has(c.req.path)) {
    await next();
    return;
  }

  const userId = c.req.header('X-User-Id')?.trim();
  const userRole = c.req.header('X-User-Role')?.trim();
  const userFhirId = c.req.header('X-User-FhirId')?.trim();
  const userName = c.req.header('X-User-Name')?.trim();

  if (!userId || !userRole || !userFhirId || !userName) {
    return c.json({ message: 'Unauthorized: Missing auth headers' }, 401);
  }

  if (!UUID_REGEX.test(userId) || !VALID_ROLES.has(userRole)) {
    return c.json({ message: 'Unauthorized: Invalid auth header values' }, 401);
  }

  c.set('currentUser', {
    id: userId,
    role: userRole as Role,
    fhirId: userFhirId,
    fullName: userName,
  });

  await next();
};
