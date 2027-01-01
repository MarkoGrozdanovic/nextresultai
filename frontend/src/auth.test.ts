import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { PageState } from './pageState';

vi.mock('oidc-client-ts', () => import('./testOidcClient'));

const PAGE: PageState = { day: 'today', view: { kind: 'live' }, query: 'ars', selectedId: 'sim:1' };

// The login state belongs to the module, so every test loads it again, with the modules it shares.
let auth: typeof import('./auth');
let http: typeof import('./api/http');
let oidc: typeof import('./testOidcClient');
const keycloak = () => oidc.UserManager.instance;

beforeEach(async () => {
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  vi.resetModules();
  auth = await import('./auth');
  http = await import('./api/http');
  // The same module that auth.ts got.
  oidc = (await import('oidc-client-ts')) as unknown as typeof oidc;
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
  history.replaceState(null, '', '/');
});

const currentAuth = () => renderHook(() => auth.useAuth()).result.current;
const unauthorized = () => new http.HttpError('refused', new Response(null, { status: 401 }));

test('uses the configured client and keeps the tokens out of the browser storage', () => {
  const { settings } = keycloak();

  expect(settings).toMatchObject({
    authority: 'https://id.example/realms/test',
    client_id: 'test-client',
    automaticSilentRenew: false,
  });
  expect(settings.userStore).toMatchObject({ store: { kind: 'memory' } });
  expect((settings.stateStore as { store: unknown }).store).toBe(sessionStorage);
});

test('a visitor without a login is logged out after the check, without an error', async () => {
  expect(currentAuth().checking).toBe(true);

  await act(() => auth.startAuth());

  expect(currentAuth()).toEqual({ checking: false });
});

test('restores the login that Keycloak still knows', async () => {
  keycloak().silentAnswers = [oidc.fakeUser('marko', ['user', 'admin'])];

  await act(() => auth.startAuth());

  expect(currentAuth().user).toEqual({ id: 'marko-id', name: 'marko', isAdmin: true });
});

test('coming back from the login page gives the page state and a clean address', async () => {
  history.replaceState(null, '', '/?state=abc&code=secret');
  keycloak().callbackAnswer = oidc.fakeUser('fan', ['user'], PAGE);

  await expect(auth.startAuth()).resolves.toEqual(PAGE);

  expect(currentAuth()).toMatchObject({ checking: false, user: { name: 'fan', isAdmin: false } });
  expect(location.search).toBe('');
  expect(keycloak().silentRequests).toEqual([]);
});

test('a failed login still goes back to the page and says it', async () => {
  history.replaceState(null, '', '/?state=abc&error=access_denied');
  keycloak().callbackAnswer = new oidc.ErrorResponse('access_denied', PAGE);

  await expect(auth.startAuth()).resolves.toEqual(PAGE);

  expect(currentAuth().user).toBeUndefined();
  expect(currentAuth().problem).toContain('did not work');
  expect(location.search).toBe('');
});

test('sends the page state to the login page, and says when it cannot be reached', async () => {
  await auth.signIn(PAGE);
  expect(keycloak().signinRedirects).toEqual([{ state: PAGE }]);
  expect(currentAuth().problem).toBeUndefined();

  keycloak().redirectError = new TypeError('Failed to fetch');
  await auth.signIn(PAGE);
  expect(currentAuth().problem).toContain('not available');
});

test('signing out forgets the user', async () => {
  oidc.logIn('fan');

  await auth.signOut();

  expect(keycloak().signouts).toBe(1);
  expect(currentAuth().user).toBeUndefined();
});

test('a refused token is renewed once, and the request is sent again', async () => {
  const old = oidc.logIn('fan');
  const renewed = { ...oidc.fakeUser('fan'), access_token: oidc.fakeUser('fan').access_token + '-2' };
  keycloak().silentAnswers = [renewed];
  const send = vi.fn<(token: string) => Promise<string>>();
  send.mockRejectedValueOnce(unauthorized()).mockResolvedValueOnce('done');

  await expect(auth.withToken(send)).resolves.toBe('done');

  expect(send.mock.calls).toEqual([[old.access_token], [renewed.access_token]]);
});

test('a request is sent at most twice, and other errors are not repeated', async () => {
  oidc.logIn('fan');
  keycloak().silentAnswers = [oidc.fakeUser('fan')];
  const refused = vi.fn().mockImplementation(() => Promise.reject(unauthorized()));
  await expect(auth.withToken(refused)).rejects.toMatchObject({ status: 401 });
  expect(refused).toHaveBeenCalledTimes(2);

  const failed = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));
  await expect(auth.withToken(failed)).rejects.toThrow('Failed to fetch');
  expect(failed).toHaveBeenCalledOnce();
});

const RETRY = { forceIframeAuth: true };

test('renews the token before it expires', async () => {
  oidc.logIn('fan');
  keycloak().silentAnswers = [oidc.fakeUser('fan')];

  await act(async () => keycloak().expire());

  expect(keycloak().silentRequests).toEqual([undefined]);
  expect(currentAuth()).toMatchObject({ user: { name: 'fan' }, problem: undefined });
});

test('two renewals at the same time send the refresh token only once', async () => {
  oidc.logIn('fan');
  keycloak().silentAnswers = [oidc.fakeUser('fan')];
  const send = vi.fn<(token: string) => Promise<string>>();
  send.mockRejectedValueOnce(unauthorized()).mockResolvedValueOnce('done');

  await act(async () => {
    const request = auth.withToken(send);
    keycloak().expire();
    await expect(request).resolves.toBe('done');
  });

  expect(keycloak().silentRequests).toHaveLength(1);
});

test('a refused refresh token is not sent again: the login of Keycloak gives new tokens', async () => {
  oidc.logIn('fan');
  keycloak().silentAnswers = [new oidc.ErrorResponse('invalid_grant'), oidc.fakeUser('fan')];

  await act(async () => keycloak().expire());

  expect(keycloak().silentRequests).toEqual([undefined, RETRY]);
  expect(currentAuth()).toMatchObject({ user: { name: 'fan' }, problem: undefined });
});

test('waits a moment before the retry if Keycloak did not answer', async () => {
  vi.useFakeTimers();
  oidc.logIn('fan');
  keycloak().silentAnswers = [new TypeError('Failed to fetch'), oidc.fakeUser('fan')];

  await act(async () => keycloak().expire());
  expect(keycloak().silentRequests).toHaveLength(1);
  await act(() => vi.advanceTimersByTimeAsync(auth.RETRY_DELAY_MS));

  expect(keycloak().silentRequests).toEqual([undefined, RETRY]);
  expect(currentAuth().user?.name).toBe('fan');
});

test('asks the user to sign in again after the second failure, and does not go on', async () => {
  oidc.logIn('fan');
  keycloak().silentAnswers = [
    new oidc.ErrorResponse('invalid_grant'),
    new oidc.ErrorResponse('login_required'),
    oidc.fakeUser('fan'),
  ];

  await act(async () => keycloak().expire());

  expect(keycloak().silentRequests).toHaveLength(2);
  expect(currentAuth().user).toBeUndefined();
  expect(currentAuth().problem).toContain('sign in again');
});
