import { expect, test } from 'vitest';
import type { Comment } from './api/comments';
import { asDeleted, EMPTY_LIST, visibleComments, withComments, withPage } from './comments';
import { testComment } from './testComment';

const comment = (id: number): Comment => testComment({ id });
const ids = (comments: Comment[]) => comments.map(({ id }) => id);

test('shows every comment once, newest first', () => {
  const page = withPage(EMPTY_LIST, { comments: [comment(3), comment(1)], nextCursor: null });

  const list = withComments(page, [comment(2), comment(3), comment(4)]);

  expect(ids(visibleComments(list))).toEqual([4, 3, 2, 1]);
});

test('a slow answer never brings back a deleted comment', () => {
  const deleted = withComments(EMPTY_LIST, [asDeleted(comment(2))]);

  const list = withPage(deleted, { comments: [comment(2), comment(1)], nextCursor: null });

  expect(visibleComments(list)[0]).toMatchObject({ id: 2, deleted: true, text: null });
});

test('a deleted comment from an older page waits for that page', () => {
  const first = withPage(EMPTY_LIST, { comments: [comment(9), comment(8)], nextCursor: 8 });

  const list = withComments(first, [asDeleted(comment(3))]);
  expect(ids(visibleComments(list))).toEqual([9, 8]);

  const all = withPage(list, { comments: [comment(5), comment(3)], nextCursor: null });
  expect(ids(visibleComments(all))).toEqual([9, 8, 5, 3]);
});

test('a new first page hides the older ones, because comments between them can be missing', () => {
  const before = withPage(EMPTY_LIST, { comments: [comment(2), comment(1)], nextCursor: null });

  const after = withPage(before, { comments: [comment(9), comment(8)], nextCursor: 8 });

  expect(ids(visibleComments(after))).toEqual([9, 8]);
});
