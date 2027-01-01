import { act } from '@testing-library/react';

/**
 * Stands in for oidc-client-ts in tests, which use it with
 * `vi.mock('oidc-client-ts', () => import('./testOidcClient'))`. There is no Keycloak: a test decides
 * how each request to it ends.
 */

interface FakeUser {
  access_token: string;
  profile: { sub: string; preferred_username: string };
  state?: unknown;
}

export class ErrorResponse extends Error {
  readonly error: string;
  readonly state: unknown;

  constructor(error: string, state?: unknown) {
    super(error);
    this.error = error;
    this.state = state;
  }
}

/** Tells the tests which storage the code under test chose. */
export class WebStorageStateStore {
  readonly store: unknown;

  constructor({ store }: { store: unknown }) {
    this.store = store;
  }
}

export class InMemoryWebStorage {
  readonly kind = 'memory';
}

export class UserManager {
  static instance: UserManager;
  readonly settings: Record<string, unknown>;
  user: FakeUser | null = null;
  /** How the next silent requests end. Without one, Keycloak knows no login. */
  silentAnswers: (FakeUser | Error)[] = [];
  /** How the callback from the login page ends. */
  callbackAnswer: FakeUser | Error = new ErrorResponse('access_denied');
  /** Set to let the way to Keycloak fail. */
  redirectError: Error | undefined;
  signinRedirects: unknown[] = [];
  signouts = 0;
  /** The arguments of every silent request. */
  silentRequests: unknown[] = [];

  private loaded: ((user: FakeUser) => void)[] = [];
  private unloaded: (() => void)[] = [];
  private expiring: (() => void)[] = [];
  readonly events = {
    addUserLoaded: (listener: (user: FakeUser) => void) => this.loaded.push(listener),
    addUserUnloaded: (listener: () => void) => this.unloaded.push(listener),
    addAccessTokenExpiring: (listener: () => void) => this.expiring.push(listener),
  };

  constructor(settings: Record<string, unknown>) {
    this.settings = settings;
    UserManager.instance = this;
  }

  load(user: FakeUser) {
    this.user = user;
    this.loaded.forEach((listener) => listener(user));
  }

  /** One minute before the access token expires. */
  expire() {
    this.expiring.forEach((listener) => listener());
  }

  getUser() {
    return Promise.resolve(this.user);
  }

  removeUser() {
    this.user = null;
    this.unloaded.forEach((listener) => listener());
    return Promise.resolve();
  }

  async signinSilent(args?: unknown) {
    this.silentRequests.push(args);
    return this.finish(this.silentAnswers.shift() ?? new ErrorResponse('login_required'));
  }

  async signinRedirectCallback() {
    return this.finish(this.callbackAnswer);
  }

  async signinRedirect(args: unknown) {
    this.signinRedirects.push(args);
    if (this.redirectError) {
      throw this.redirectError;
    }
  }

  async signoutRedirect() {
    this.signouts++;
    await this.removeUser();
    if (this.redirectError) {
      throw this.redirectError;
    }
  }

  private finish(answer: FakeUser | Error): FakeUser {
    if (answer instanceof Error) {
      throw answer;
    }
    this.load(answer);
    return answer;
  }
}

/** A user as the library gives it. The roles are only in the access token, as in Keycloak. */
export function fakeUser(name: string, roles = ['user'], state?: unknown): FakeUser {
  const claims = btoa(JSON.stringify({ realm_access: { roles } }));
  return {
    access_token: `header.${claims}.signature-of-${name}`,
    profile: { sub: `${name}-id`, preferred_username: name },
    state,
  };
}

/** Logs the user in, as after the login page. */
export function logIn(name: string, roles?: string[]): FakeUser {
  const user = fakeUser(name, roles);
  act(() => UserManager.instance.load(user));
  return user;
}
