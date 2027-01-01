import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { Comment } from '../api/comments';
import type { CommentEvent, LiveSession } from '../api/live';
import type { Draft } from '../pageState';
import { testComment } from '../testComment';
import { ErrorResponse, fakeUser, logIn, UserManager } from '../testOidcClient';
import { Comments } from './Comments';

vi.mock('oidc-client-ts', () => import('../testOidcClient'));

const fetchMock = vi.fn<(url: string, init: RequestInit) => Promise<Response>>();

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal('fetch', fetchMock);
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
});

afterEach(async () => {
  await act(() => UserManager.instance.removeUser());
  UserManager.instance.silentAnswers = [];
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  fetchMock.mockReset();
});

const settle = () => act(() => vi.advanceTimersByTimeAsync(0));

/** Pages by cursor, "first" for the first one. Writes get the given answers, one after another. */
function serverHas(pages: Record<string, Comment[]>, ...writes: (Response | Error)[]) {
  const cursors = Object.keys(pages).filter((key) => key !== 'first');
  fetchMock.mockImplementation(async (url, init) => {
    if (init.method !== 'GET') {
      const answer = writes.shift() ?? new Response(null, { status: 500 });
      if (answer instanceof Error) {
        throw answer;
      }
      return answer;
    }
    const cursor = new URL(url, location.href).searchParams.get('cursor') ?? 'first';
    const next = cursor === 'first' ? cursors[0] : cursors[cursors.indexOf(cursor) + 1];
    return Response.json({ comments: pages[cursor], nextCursor: next ? Number(next) : null });
  });
}

/** A connection to the gateway. The test sends the events itself. */
function liveSession() {
  const handlers = new Set<(event: CommentEvent) => void>();
  const session: LiveSession = {
    subscribeToComments: vi.fn((_matchId, onEvent) => {
      handlers.add(onEvent);
      return () => void handlers.delete(onEvent);
    }),
  };
  const send = (comment: Comment) =>
    act(() =>
      handlers.forEach((handle) =>
        handle({
          version: 1,
          type: comment.deleted ? 'COMMENT_DELETED' : 'COMMENT_CREATED',
          occurredAt: '2026-12-21T19:40:00Z',
          commentId: comment.id,
          matchId: comment.matchId,
          authorId: comment.author.id,
          authorName: comment.author.name,
          text: comment.text,
          createdAt: comment.createdAt,
        }),
      ),
    );
  return { session, send, handlers };
}

async function renderComments(live?: LiveSession, firstDraft?: Draft) {
  const onSignIn = vi.fn();
  const onDraft = vi.fn();
  const comments = (session?: LiveSession) => (
    <Comments
      matchId="sim:1"
      live={session}
      firstDraft={firstDraft}
      onDraft={onDraft}
      onSignIn={onSignIn}
    />
  );
  const view = render(comments(live));
  await settle();
  const reconnect = async (next: LiveSession) => {
    view.rerender(comments(next));
    await settle();
  };
  return { ...view, onSignIn, onDraft, reconnect };
}

const items = () => screen.queryAllByRole('listitem');
const texts = () =>
  items().map((item) => item.querySelector('.comment-text, .comment-note')?.textContent);
const textBox = () => screen.getByRole<HTMLTextAreaElement>('textbox', { name: 'Your comment' });
const postButton = () => screen.getByRole<HTMLButtonElement>('button', { name: 'Post' });
const requests = (method: string) =>
  fetchMock.mock.calls.filter(([, init]) => init.method === method);

async function click(element: HTMLElement) {
  fireEvent.click(element);
  await settle();
}

async function post(text: string) {
  fireEvent.change(textBox(), { target: { value: text } });
  await click(postButton());
}

test('loads the comments without a token, also for a logged-in user', async () => {
  logIn('fan');
  serverHas({ first: [testComment({ id: 2 }), testComment({ id: 1 })] });
  await renderComments();

  expect(texts()).toEqual(['Comment 2', 'Comment 1']);
  expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull();
  const [url, init] = requests('GET')[0] ?? [];
  expect(url).toBe('/api/comments?matchId=sim%3A1');
  expect(init?.headers).toEqual({});
});

test('loads older comments with the cursor until the last page', async () => {
  serverHas({ first: [testComment({ id: 9 })], '9': [testComment({ id: 4 })] });
  await renderComments();

  await click(screen.getByRole('button', { name: 'Load more' }));

  expect(texts()).toEqual(['Comment 9', 'Comment 4']);
  expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull();
});

test('shows the text as it was written, never as HTML', async () => {
  const text = '<img src=x onerror="alert(1)"> <b>bold</b>\nsecond line &amp;';
  serverHas({ first: [testComment({ text })] });
  await renderComments();

  expect(texts()).toEqual([text]);
  expect(document.querySelector('.comment img, .comment-text *')).toBeNull();
});

test('a visitor signs in to comment and has no delete buttons', async () => {
  serverHas({ first: [testComment()] });
  const { onSignIn } = await renderComments();
  // The page knows that there is no user only after the check. Here, a logout ends it.
  logIn('fan');
  const { startAuth } = await import('../auth');
  await act(async () => {
    await UserManager.instance.removeUser();
    await startAuth();
  });

  expect(screen.queryByRole('textbox')).toBeNull();
  expect(screen.queryByRole('button', { name: /Delete/ })).toBeNull();
  await click(screen.getByRole('button', { name: 'Sign in to comment' }));
  expect(onSignIn).toHaveBeenCalledOnce();
});

test('counts the characters and accepts 1 to 500 of them', async () => {
  logIn('fan');
  serverHas({ first: [] });
  await renderComments();
  const type = (value: string) => fireEvent.change(textBox(), { target: { value } });
  expect(postButton().disabled).toBe(true);

  type('   ');
  expect(postButton().disabled).toBe(true);
  type(` ${'😀'.repeat(500)} `);
  expect(screen.getByText('500/500')).toBeDefined();
  expect(postButton().disabled).toBe(false);
  type('a'.repeat(501));
  expect(screen.getByText('501/500')).toBeDefined();
  expect(postButton().disabled).toBe(true);
});

test('posts with the token and shows the comment once, also when its event arrives', async () => {
  const { access_token } = logIn('fan');
  const created = testComment({ id: 5, text: 'What a goal!' });
  serverHas({ first: [testComment({ id: 1 })] }, Response.json(created, { status: 201 }));
  const { session, send } = liveSession();
  await renderComments(session);

  await post('  What a goal!\n');
  send(created);

  expect(texts()).toEqual(['What a goal!', 'Comment 1']);
  expect(textBox().value).toBe('');
  const [url, init] = requests('POST')[0] ?? [];
  expect(url).toBe('/api/comments');
  expect(init?.body).toBe('{"matchId":"sim:1","text":"What a goal!"}');
  expect(init?.headers).toMatchObject({ Authorization: `Bearer ${access_token}` });
});

test('after too many comments, says how long to wait and keeps the text', async () => {
  logIn('fan');
  const tooMany = new Response(null, { status: 429, headers: { 'Retry-After': '42' } });
  serverHas({ first: [] }, tooMany);
  await renderComments();

  await post('Again');

  const message = (seconds: number) =>
    `You're commenting too fast, try again in ${seconds} s`;
  expect(screen.getByRole('alert').textContent).toBe(message(42));
  expect(textBox().value).toBe('Again');
  expect(postButton().disabled).toBe(true);

  await act(() => vi.advanceTimersByTimeAsync(2_000));
  expect(screen.getByText(message(40))).toBeDefined();
  await act(() => vi.advanceTimersByTimeAsync(40_000));
  expect(screen.queryByRole('alert')).toBeNull();
  expect(postButton().disabled).toBe(false);
});

test('renews a refused token once and posts again', async () => {
  logIn('fan');
  UserManager.instance.silentAnswers = [fakeUser('fan')];
  serverHas(
    { first: [] },
    new Response(null, { status: 401 }),
    Response.json(testComment({ id: 5, text: 'Hello' }), { status: 201 }),
  );
  await renderComments();

  await post('Hello');

  expect(requests('POST')).toHaveLength(2);
  expect(texts()).toEqual(['Hello']);
});

test('keeps the text when the login is over, and offers the sign-in once', async () => {
  logIn('fan');
  // Both attempts to renew fail.
  UserManager.instance.silentAnswers = [
    new ErrorResponse('invalid_grant'),
    new ErrorResponse('login_required'),
  ];
  serverHas({ first: [] }, new Response(null, { status: 401 }));
  const { onSignIn, onDraft } = await renderComments();

  await post('Hello');

  expect(screen.getAllByRole('alert').map((alert) => alert.textContent)).toEqual([
    'Your login has ended. Please sign in again.',
  ]);
  expect(textBox().value).toBe('Hello');
  expect(onDraft).toHaveBeenLastCalledWith({ matchId: 'sim:1', text: 'Hello' });
  await click(screen.getByRole('button', { name: 'Sign in to post' }));
  expect(onSignIn).toHaveBeenCalledOnce();

  // With a new login, it can be posted.
  logIn('fan');
  expect(postButton().disabled).toBe(false);
  expect(textBox().value).toBe('Hello');
});

test('starts with the text from before the login, but only in its own match', async () => {
  logIn('fan');
  serverHas({ first: [] });
  const { unmount } = await renderComments(undefined, { matchId: 'sim:1', text: 'Hello' });
  expect(textBox().value).toBe('Hello');
  unmount();

  await renderComments(undefined, { matchId: 'sim:2', text: 'Hello' });
  expect(textBox().value).toBe('');
});

test('keeps the text when posting fails', async () => {
  logIn('fan');
  serverHas({ first: [] }, new TypeError('Failed to fetch'));
  await renderComments();

  await post('Hello');

  expect(screen.getByRole('alert').textContent).toContain('Could not post');
  expect(textBox().value).toBe('Hello');
  expect(postButton().disabled).toBe(false);
});

test('Escape does not reach the page while there is text to lose', async () => {
  logIn('fan');
  serverHas({ first: [] });
  await renderComments();

  // fireEvent returns false if the default was prevented.
  expect(fireEvent.keyDown(textBox(), { key: 'Escape' })).toBe(true);
  fireEvent.change(textBox(), { target: { value: 'Draft' } });
  expect(fireEvent.keyDown(textBox(), { key: 'Escape' })).toBe(false);
});

test('a user deletes only own comments, after a question', async () => {
  logIn('fan');
  const other = testComment({ id: 2, author: { id: 'marko-id', name: 'marko' } });
  serverHas({ first: [other, testComment({ id: 1 })] }, new Response(null, { status: 204 }));
  await renderComments();
  const [othersItem, ownItem] = items() as [HTMLElement, HTMLElement];
  expect(within(othersItem).queryByRole('button')).toBeNull();

  await click(within(ownItem).getByRole('button', { name: /Delete/ }));
  await click(screen.getByRole('button', { name: 'Cancel' }));
  expect(requests('DELETE')).toHaveLength(0);

  await click(within(ownItem).getByRole('button', { name: /Delete/ }));
  await click(screen.getByRole('button', { name: 'Yes, delete' }));

  expect(requests('DELETE')[0]?.[0]).toBe('/api/comments/1');
  expect(texts()).toEqual(['Comment 2', 'This comment was deleted.']);
  expect(document.activeElement).toBe(ownItem);
});

test('an administrator may delete every comment, and a failure keeps it', async () => {
  logIn('marko', ['user', 'admin']);
  serverHas({ first: [testComment()] }, new Response(null, { status: 503 }));
  await renderComments();

  await click(screen.getByRole('button', { name: 'Delete the comment of fan' }));
  await click(screen.getByRole('button', { name: 'Yes, delete' }));

  expect(screen.getByRole('alert').textContent).toContain('Could not delete');
  expect(texts()).toEqual(['Comment 1']);
});

test('adds new comments at the top and marks deleted ones live', async () => {
  serverHas({ first: [testComment({ id: 1 })] });
  const { session, send, handlers } = liveSession();
  const { unmount } = await renderComments(session);
  expect(session.subscribeToComments).toHaveBeenCalledWith('sim:1', expect.any(Function));

  send(testComment({ id: 2 }));
  send(testComment({ id: 2 }));
  expect(texts()).toEqual(['Comment 2', 'Comment 1']);

  send(testComment({ id: 1, text: null, deleted: true }));
  expect(texts()).toEqual(['Comment 2', 'This comment was deleted.']);

  unmount();
  expect(handlers.size).toBe(0);
});

test('loads the comments again after a reconnect', async () => {
  serverHas({ first: [testComment({ id: 1 })] });
  const { reconnect } = await renderComments(liveSession().session);
  serverHas({ first: [testComment({ id: 2 }), testComment({ id: 1 })] });

  const next = liveSession();
  await reconnect(next.session);
  next.send(testComment({ id: 3 }));

  expect(texts()).toEqual(['Comment 3', 'Comment 2', 'Comment 1']);
});

test('a failed load is calm and can be repeated', async () => {
  fetchMock.mockImplementation(async () => new Response(null, { status: 503 }));
  await renderComments();
  expect(screen.getByText(/Could not load the comments/)).toBeDefined();
  expect(screen.queryByRole('alert')).toBeNull();

  serverHas({ first: [testComment()] });
  await click(screen.getByRole('button', { name: 'Try again' }));

  expect(texts()).toEqual(['Comment 1']);
  expect(screen.queryByText(/Could not load/)).toBeNull();
});
