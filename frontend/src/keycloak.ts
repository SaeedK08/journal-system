import Keycloak from 'keycloak-js';

export const keycloak = new Keycloak({
  url: import.meta.env.VITE_KEYCLOAK_URL || 'https://skassab-keycloak.app.cloud.cbh.kth.se',
  realm: import.meta.env.VITE_KEYCLOAK_REALM || 'journal',
  clientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'journal-frontend',
});

let initPromise: Promise<boolean> | null = null;

export function initKeycloak(): Promise<boolean> {
  if (!initPromise) {
    initPromise = keycloak.init({
      onLoad: 'login-required',
      pkceMethod: 'S256',
      checkLoginIframe: false,
    });
  }
  return initPromise;
}
