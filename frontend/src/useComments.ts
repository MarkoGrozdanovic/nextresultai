import { useCallback, useEffect, useState } from 'react';
import { deleteComment, fetchComments, postComment, type Comment } from './api/comments';
import type { LiveSession } from './api/live';
import { withToken } from './auth';
import {
  asDeleted,
  commentOf,
  EMPTY_LIST,
  visibleComments,
  withComments,
  withPage,
} from './comments';

type LoadState = 'loading' | 'idle' | 'failed';

interface Result {
  /** Newest first. Undefined until something is known. */
  comments?: Comment[] | undefined;
  /** True if the last load of the newest comments failed. */
  failed: boolean;
  reload: () => void;
  hasMore: boolean;
  more: LoadState;
  loadMore: () => Promise<void>;
  /** Both fail with the error of the request. */
  post: (text: string) => Promise<void>;
  remove: (comment: Comment) => Promise<void>;
}

/**
 * The comments of one match, with the live ones. Mount it with the match id as key. The newest page is
 * loaded again after every reconnect, because the gateway has no replay.
 */
export function useComments(matchId: string, live: LiveSession | undefined): Result {
  const [list, setList] = useState(EMPTY_LIST);
  const [failed, setFailed] = useState(false);
  const [more, setMore] = useState<LoadState>('idle');
  const [reloads, setReloads] = useState(0);
  const add = useCallback(
    (comment: Comment) => setList((previous) => withComments(previous, [comment])),
    [],
  );

  // Before the load, so that no comment is missed between the two.
  useEffect(
    () => live?.subscribeToComments(matchId, (event) => add(commentOf(event))),
    [live, matchId, add],
  );

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    fetchComments(matchId, undefined, signal).then(
      (page) => {
        if (!signal.aborted) {
          setList((previous) => withPage(previous, page));
          setFailed(false);
        }
      },
      (error: unknown) => {
        if (!signal.aborted) {
          console.error('Could not load the comments', error);
          setFailed(true);
        }
      },
    );
    return () => controller.abort();
  }, [matchId, live, reloads]);

  const { nextCursor } = list;
  const loadMore = async () => {
    if (typeof nextCursor !== 'number' || more === 'loading') {
      return;
    }
    setMore('loading');
    try {
      const page = await fetchComments(matchId, nextCursor);
      // After a reconnect, the list has started again and this page may not fit any more.
      setList((previous) =>
        previous.nextCursor === nextCursor ? withPage(previous, page) : previous,
      );
      setMore('idle');
    } catch (error) {
      console.error('Could not load older comments', error);
      setMore('failed');
    }
  };

  const nothingKnown = nextCursor === undefined && list.known.length === 0;
  return {
    comments: nothingKnown ? undefined : visibleComments(list),
    failed,
    reload: () => setReloads((count) => count + 1),
    hasMore: typeof nextCursor === 'number',
    more,
    loadMore,
    post: async (text) => add(await withToken((token) => postComment(matchId, text, token))),
    remove: async (comment) => {
      await withToken((token) => deleteComment(comment.id, token));
      add(asDeleted(comment));
    },
  };
}
