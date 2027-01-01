import { getJson, request } from './http';

/** The JSON of the comment service. Keep it equal to CommentResponse and CommentPageResponse there. */

export interface Comment {
  /** A newer comment has a higher id. */
  id: number;
  matchId: string;
  author: { id: string; name: string };
  /** Plain text that can contain anything. Never show it as HTML. Null if the comment is deleted. */
  text: string | null;
  /** ISO 8601 in UTC. */
  createdAt: string;
  deleted: boolean;
}

export interface CommentPage {
  /** Newest first. */
  comments: Comment[];
  /** The cursor of the next page, null on the last one. */
  nextCursor: number | null;
}

/** Counted in Unicode characters after the trim, like NewComment in the comment service. */
export const MAX_COMMENT_LENGTH = 500;

/** One page of comments. Everybody may read them, so it sends no token. */
export function fetchComments(
  matchId: string,
  cursor?: number,
  signal?: AbortSignal,
): Promise<CommentPage> {
  return getJson('/api/comments', { matchId, cursor: cursor?.toString() }, signal);
}

export async function postComment(matchId: string, text: string, token: string): Promise<Comment> {
  const response = await request('/api/comments', {
    method: 'POST',
    body: { matchId, text },
    token,
  });
  return (await response.json()) as Comment;
}

export async function deleteComment(id: number, token: string): Promise<void> {
  await request(`/api/comments/${id}`, { method: 'DELETE', token });
}
