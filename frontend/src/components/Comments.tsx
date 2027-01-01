import { useRef, useState, type KeyboardEvent } from 'react';
import type { Comment } from '../api/comments';
import type { LiveSession } from '../api/live';
import { useAuth, type AuthUser } from '../auth';
import { formatShortDate, formatTime } from '../format';
import type { Draft } from '../pageState';
import { useComments } from '../useComments';
import { CommentForm } from './CommentForm';

interface Props {
  matchId: string;
  live: LiveSession | undefined;
  /** The text from before the login. It is used only for its own match. */
  firstDraft: Draft | undefined;
  /** Gets every change of the text, so that it can survive the way to the login page. */
  onDraft: (draft: Draft) => void;
  onSignIn: () => void;
}

/** The comments of one match, and the form for a new one. Mount it with the match id as key. */
export function Comments({ matchId, live, firstDraft, onDraft, onSignIn }: Props) {
  const { checking, user, problem } = useAuth();
  const { comments, failed, reload, hasMore, more, loadMore, post, remove } = useComments(
    matchId,
    live,
  );
  const [text, setText] = useState(firstDraft?.matchId === matchId ? firstDraft.text : '');
  const changeText = (next: string) => {
    setText(next);
    onDraft({ matchId, text: next });
  };

  return (
    <>
      {!user && !checking && (
        <>
          {problem && (
            <p className="comment-problem" role="alert">
              {problem}
            </p>
          )}
          {text === '' && (
            <button type="button" className="text-button comment-sign-in" onClick={onSignIn}>
              Sign in to comment
            </button>
          )}
        </>
      )}
      {/* If the login ends while the user writes, the text stays. */}
      {(user || text !== '') && (
        <CommentForm
          text={text}
          onChange={changeText}
          onPost={post}
          onSignIn={user ? undefined : onSignIn}
        />
      )}
      {failed && (
        // No alert: the match is the reason for the visit, and the comments are an extra.
        <p className="comment-problem">
          Could not load the comments.{' '}
          <button type="button" className="link-button" onClick={reload}>
            Try again
          </button>
        </p>
      )}
      {!comments && !failed && <div className="skeleton comment-skeleton" aria-hidden="true" />}
      {comments?.length === 0 && <p className="comment-note">No comments yet.</p>}
      {comments && comments.length > 0 && (
        <ul className="comments" aria-label="Comments">
          {comments.map((comment) => (
            <CommentItem
              key={comment.id}
              comment={comment}
              onDelete={mayDelete(user, comment) ? () => remove(comment) : undefined}
            />
          ))}
        </ul>
      )}
      {more === 'failed' && (
        <p className="comment-problem" role="alert">
          Could not load older comments. Please try again.
        </p>
      )}
      {hasMore && (
        <button
          type="button"
          className="text-button comments-more"
          disabled={more === 'loading'}
          onClick={() => void loadMore()}
        >
          {more === 'loading' ? 'Loading…' : 'Load more'}
        </button>
      )}
    </>
  );
}

/** The same rule as Comment.canBeDeletedBy in the comment service, which checks it again. */
function mayDelete(user: AuthUser | undefined, comment: Comment): boolean {
  return !comment.deleted && user !== undefined && (user.isAdmin || user.id === comment.author.id);
}

interface ItemProps {
  comment: Comment;
  /** Undefined if the user may not delete it. */
  onDelete: (() => Promise<void>) | undefined;
}

function CommentItem({ comment, onDelete }: ItemProps) {
  const item = useRef<HTMLLIElement>(null);
  const [step, setStep] = useState<'idle' | 'asking' | 'deleting'>('idle');
  const [failed, setFailed] = useState(false);
  const { author, text, createdAt, deleted } = comment;

  const close = () => {
    setStep('idle');
    // The button with the focus disappears, and the focus must not jump to the top of the page.
    item.current?.focus();
  };
  const confirm = async () => {
    setStep('deleting');
    setFailed(false);
    try {
      await onDelete?.();
    } catch (error) {
      console.error('Could not delete the comment', error);
      setFailed(true);
    }
    close();
  };
  const cancelOnEscape = (event: KeyboardEvent) => {
    if (event.key === 'Escape') {
      // The page would close the panel with the same key.
      event.preventDefault();
      close();
    }
  };

  return (
    <li ref={item} className="comment" tabIndex={-1}>
      <p className="comment-head">
        <b>{author.name}</b>
        <time dateTime={createdAt}>
          {formatShortDate(new Date(createdAt))}, {formatTime(createdAt)}
        </time>
        {onDelete && step === 'idle' && (
          <button
            type="button"
            className="link-button"
            aria-label={`Delete the comment of ${author.name}`}
            onClick={() => setStep('asking')}
          >
            Delete
          </button>
        )}
      </p>
      {deleted ? (
        <p className="comment-note">This comment was deleted.</p>
      ) : (
        // React writes it as text, so HTML in it stays visible as characters.
        <p className="comment-text">{text}</p>
      )}
      {onDelete && step !== 'idle' && (
        <div
          className="comment-confirm"
          role="group"
          aria-label="Delete this comment?"
          onKeyDown={cancelOnEscape}
        >
          <span>Delete this comment?</span>
          <button
            type="button"
            className="link-button"
            disabled={step === 'deleting'}
            onClick={() => void confirm()}
          >
            Yes, delete
          </button>
          <button
            type="button"
            className="link-button"
            autoFocus
            disabled={step === 'deleting'}
            onClick={close}
          >
            Cancel
          </button>
        </div>
      )}
      {failed && !deleted && (
        <p className="comment-problem" role="alert">
          Could not delete the comment. Please try again.
        </p>
      )}
    </li>
  );
}
