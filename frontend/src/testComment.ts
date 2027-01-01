import type { Comment } from './api/comments';

/** A comment of the user "fan" for tests. */
export function testComment(overrides: Partial<Comment> = {}): Comment {
  return {
    id: 1,
    matchId: 'sim:1',
    author: { id: 'fan-id', name: 'fan' },
    text: `Comment ${overrides.id ?? 1}`,
    createdAt: '2026-12-21T19:30:00Z',
    deleted: false,
    ...overrides,
  };
}
