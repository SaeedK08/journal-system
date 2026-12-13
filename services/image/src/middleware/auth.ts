import type { MiddlewareHandler } from 'hono';
import { createRemoteJWKSet, jwtVerify } from 'jose';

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

export type TokenVerifier = (token: string) => Promise<Record<string, unknown>>;

const DEFAULT_JWKS_URI =
  'https://skassab-keycloak.app.cloud.cbh.kth.se/realms/journal/protocol/openid-connect/certs';
const DEFAULT_ISSUER_URI =
  'https://skassab-keycloak.app.cloud.cbh.kth.se/realms/journal';

const OPEN_PATHS = new Set(['/api/ping']);
const VALID_ROLES = new Set<string>(['PATIENT', 'STAFF', 'DOCTOR']);
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function createKeycloakVerifier(): TokenVerifier {
  const jwksUri = process.env.KEYCLOAK_JWK_SET_URI || DEFAULT_JWKS_URI;
  const issuer = process.env.KEYCLOAK_ISSUER_URI || DEFAULT_ISSUER_URI;
  const jwks = createRemoteJWKSet(new URL(jwksUri));

  return async (token: string) => {
    const { payload } = await jwtVerify(token, jwks, { issuer });
    return payload as Record<string, unknown>;
  };
}

function extractRole(payload: Record<string, unknown>): Role | null {
  const realmAccess = payload.realm_access as { roles?: unknown } | undefined;
  if (!realmAccess || !Array.isArray(realmAccess.roles)) {
    return null;
  }
  for (const r of realmAccess.roles) {
    if (typeof r === 'string' && VALID_ROLES.has(r)) {
      return r as Role;
    }
  }
  return null;
}

export function createAuthMiddleware(
  verifyToken: TokenVerifier = createKeycloakVerifier(),
): MiddlewareHandler<AppEnv> {
  return async (c, next) => {
    if (c.req.method === 'OPTIONS' || OPEN_PATHS.has(c.req.path)) {
      await next();
      return;
    }

    const authHeader = c.req.header('Authorization');
    if (!authHeader || !authHeader.startsWith('Bearer ')) {
      return c.json({ message: 'Unauthorized: Missing Bearer token' }, 401);
    }

    const token = authHeader.slice('Bearer '.length).trim();
    if (!token) {
      return c.json({ message: 'Unauthorized: Empty Bearer token' }, 401);
    }

    let payload: Record<string, unknown>;
    try {
      payload = await verifyToken(token);
    } catch {
      return c.json({ message: 'Unauthorized: Invalid or expired token' }, 401);
    }

    const userId = typeof payload.sub === 'string' ? payload.sub.trim() : '';
    const userRole = extractRole(payload);
    const userFhirId = typeof payload.fhirId === 'string' ? payload.fhirId.trim() : '';
    const userName = typeof payload.name === 'string' ? payload.name.trim() : '';

    if (!userId || !UUID_REGEX.test(userId) || !userRole || !userFhirId || !userName) {
      return c.json({ message: 'Unauthorized: Token is missing required claims' }, 401);
    }

    c.set('currentUser', {
      id: userId,
      role: userRole,
      fhirId: userFhirId,
      fullName: userName,
    });

    await next();
  };
}
