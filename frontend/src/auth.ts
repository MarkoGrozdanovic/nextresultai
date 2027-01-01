import { jwtDecode } from 'jwt-decode';
import {
  ErrorResponse,
  InMemoryWebStorage,
  UserManager,
  WebStorageStateStore,
  type User,
} from 'oidc-client-ts';
import { useSyncExternalStore } from 'react';
import { HttpError } from './api/http';
import type { PageState } from './pageState';

/**
 * The login with Keycloak: Authorization Code with PKCE. Everything about tokens is in this file. They
 * are only in memory, so other code gets one for a single request from withToken.
 */

const REALM_URL =
  import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:18081/realms/nextresultai';
const CLIENT_ID = import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'nextresultai-frontend';
const PAGE_URL = `${location.origin}/`;

/** How long to wait before the second attempt if Keycloak did not answer the first one. */
export const RETRY_DELAY_MS = 2_000;

/** The page of Keycloak where users change their name, email and password. */
export const ACCOUNT_URL = `${REALM_URL}/account`;

export interface AuthUser {
  /** Equal to the author id of the user's comments. */
  id: string;
  name: string;
  /** Only decides what the page offers. The services check the token themselves. */
  isAdmin: boolean;
}

export interface Auth {
  /** True until the page knows if the visitor is still logged in from before. */
  checking: boolean;
  user?: AuthUser | undefined;
  /** What went wrong with the login, as text for the visitor. */
  problem?: string | undefined;
}

const manager = new UserManager({
  authority: REALM_URL,
  client_id: CLIENT_ID,
  redirect_uri: PAGE_URL,
  silent_redirect_uri: PAGE_URL,
  post_logout_redirect_uri: PAGE_URL,
  scope: 'openid',
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  // No tokens: only the PKCE value and the page state, which must survive the way to Keycloak. They
  // are removed when the visitor comes back.
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
  // The library would renew on its own and could send the refresh token at the same time as
  // withToken. Each one works only once, so every renewal goes through renewToken.
  automaticSilentRenew: false,
  requestTimeoutInSeconds: 10,
});

let auth: Auth = { checking: true };
const listeners = new Set<() => void>();

function update(changes: Partial<Auth>) {
  auth = { ...auth, ...changes };
  listeners.forEach((listener) => listener());
}

// Login, renewal and logout all end here, whoever started them.
manager.events.addUserLoaded((user) => update({ user: toAuthUser(user), problem: undefined }));
manager.events.addUserUnloaded(() => update({ user: undefined }));
// One minute before the access token expires. A failure is already handled and shown.
manager.events.addAccessTokenExpiring(() => void renewToken().catch(() => undefined));

function toAuthUser(user: User): AuthUser {
  // Keycloak puts the roles only into the access token.
  const claims = jwtDecode<{ realm_access?: { roles?: string[] } }>(user.access_token);
  return {
    id: user.profile.sub,
    name: user.profile.preferred_username ?? 'Account',
    isAdmin: claims.realm_access?.roles?.includes('admin') ?? false,
  };
}

/** The login state of the visitor. Renders again when it changes. */
export function useAuth(): Auth {
  return useSyncExternalStore(subscribe, () => auth);
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => void listeners.delete(listener);
}

/** Tells if Keycloak opened this page in the hidden frame of restoreLogin. */
export function isSilentCallback(): boolean {
  return window.parent !== window && isCallback();
}

/** Hands the answer of Keycloak from the hidden frame to the real page. */
export function finishSilentCallback(): Promise<void> {
  return manager.signinSilentCallback();
}

function isCallback(): boolean {
  const params = new URLSearchParams(location.search);
  return params.has('state') && (params.has('code') || params.has('error'));
}

/**
 * Call once, before the first render. If the visitor comes back from the login page, this finishes the
 * login and returns what they saw before it. Otherwise it looks for an older login in the background.
 */
export async function startAuth(): Promise<PageState | undefined> {
  if (!isCallback()) {
    void restoreLogin();
    return undefined;
  }
  try {
    const user = await manager.signinRedirectCallback();
    update({ checking: false });
    return user.state as PageState | undefined;
  } catch (error) {
    console.error('The login failed', error);
    update({ checking: false, problem: 'The sign-in did not work. Please try again.' });
    return error instanceof ErrorResponse ? (error.state as PageState | undefined) : undefined;
  } finally {
    // The code works only once, so a reload must not send it again.
    history.replaceState(null, '', '/');
  }
}

/** Keycloak remembers the login, but the tokens are gone after a reload. Gets new ones without a page. */
async function restoreLogin() {
  try {
    await manager.signinSilent();
  } catch (error) {
    if (!isNotLoggedIn(error)) {
      console.error('Could not look for an older login', error);
    }
  } finally {
    update({ checking: false });
  }
}

/** Opens the login page of Keycloak. The page state comes back from startAuth. */
export async function signIn(pageState: PageState): Promise<void> {
  update({ problem: undefined });
  try {
    await manager.signinRedirect({ state: pageState });
  } catch (error) {
    console.error('Could not open the login page', error);
    update({ problem: 'The sign-in is not available right now. Please try again later.' });
  }
}

/** Ends the login here and in Keycloak. */
export async function signOut(): Promise<void> {
  try {
    await manager.signoutRedirect();
  } catch (error) {
    console.error('Could not sign out of Keycloak', error);
    update({ problem: 'You are signed out only on this page. Please sign in and out again later.' });
  }
}

/**
 * Sends a request with the access token. If the service refuses the token, for example because the
 * computer was asleep while it expired, this renews it and sends the request once more.
 */
export async function withToken<T>(send: (token: string) => Promise<T>): Promise<T> {
  const user = await manager.getUser();
  try {
    return await send(user?.access_token ?? '');
  } catch (error) {
    if (!(error instanceof HttpError && error.status === 401)) {
      throw error;
    }
  }
  return send(await renewToken());
}

let renewal: Promise<string> | undefined;

/** Gets a new access token. Calls at the same time share one renewal. */
function renewToken(): Promise<string> {
  renewal ??= renewOrEndLogin().finally(() => (renewal = undefined));
  return renewal;
}

/**
 * Tries it twice, then asks the user to sign in again. The second attempt uses the login that Keycloak
 * remembers and never the same refresh token: the first answer may be lost, and Keycloak takes a token
 * that comes twice for a stolen one.
 */
async function renewOrEndLogin(): Promise<string> {
  try {
    return await requestToken();
  } catch (error) {
    console.error('Could not renew the access token, trying once more', error);
    if (!(error instanceof ErrorResponse)) {
      await new Promise((resolve) => setTimeout(resolve, RETRY_DELAY_MS));
    }
  }
  try {
    return await requestToken({ forceIframeAuth: true });
  } catch (error) {
    console.error('Could not renew the access token', error);
    await manager.removeUser();
    update({ problem: 'Your login has ended. Please sign in again.' });
    throw error;
  }
}

async function requestToken(options?: { forceIframeAuth: boolean }): Promise<string> {
  const user = await manager.signinSilent(options);
  if (!user) {
    throw new Error('Keycloak sent no user');
  }
  return user.access_token;
}

/** The normal answer of Keycloak for a visitor who is not logged in. */
function isNotLoggedIn(error: unknown): boolean {
  return (
    error instanceof ErrorResponse &&
    ['login_required', 'interaction_required'].includes(error.error ?? '')
  );
}
