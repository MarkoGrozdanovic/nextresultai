/// <reference types="vite/client" />

interface ViteTypeOptions {
  strictImportMetaEnv: unknown;
}

/** Set in the .env file of the project root. Missing ones get the local defaults of auth.ts. */
interface ImportMetaEnv {
  /** Address of the Keycloak realm for the browser. It is also the issuer of the tokens. */
  readonly VITE_KEYCLOAK_URL?: string;
  readonly VITE_KEYCLOAK_CLIENT_ID?: string;
}
