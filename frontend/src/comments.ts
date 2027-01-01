import type { Comment, CommentPage } from './api/comments';
import type { CommentEvent } from './api/live';

/** The comments of one match that the page knows, from the REST API and from live events. */
export interface CommentList {
  /** Newest first, without duplicates. */
  known: Comment[];
  /** The cursor of the next page. Null after the last page, undefined before the first one. */
  nextCursor: number | null | undefined;
}

export const EMPTY_LIST: CommentList = { known: [], nextCursor: undefined };

/**
 * Adds comments in any order. The same comment can arrive from an own request, an event and a load,
 * and a slow answer can be older than an event. Nothing is ever undeleted, so "deleted" wins.
 */
export function withComments(list: CommentList, comments: Comment[]): CommentList {
  const byId = new Map(list.known.map((comment) => [comment.id, comment]));
  for (const comment of comments) {
    if (!byId.get(comment.id)?.deleted) {
      byId.set(comment.id, comment);
    }
  }
  return { ...list, known: [...byId.values()].sort((a, b) => b.id - a.id) };
}

/**
 * Adds a page from the REST API. A first page starts the list again, because comments can be missing
 * between it and the older pages.
 */
export function withPage(list: CommentList, page: CommentPage): CommentList {
  return { ...withComments(list, page.comments), nextCursor: page.nextCursor };
}

/**
 * The comments to show. Older ones than the loaded pages are known from the event of their deletion or
 * from before a reconnect. They wait for their page, or the list would have a gap.
 */
export function visibleComments({ known, nextCursor }: CommentList): Comment[] {
  return known.filter(({ id }) => id >= (nextCursor ?? 0));
}

export function commentOf(event: CommentEvent): Comment {
  return {
    id: event.commentId,
    matchId: event.matchId,
    author: { id: event.authorId, name: event.authorName },
    text: event.text,
    createdAt: event.createdAt,
    deleted: event.type === 'COMMENT_DELETED',
  };
}

export function asDeleted(comment: Comment): Comment {
  return { ...comment, text: null, deleted: true };
}
