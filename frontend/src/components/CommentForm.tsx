import { useId, useState, type KeyboardEvent, type SubmitEvent } from 'react';
import { MAX_COMMENT_LENGTH } from '../api/comments';
import { HttpError } from '../api/http';
import { useCountdown } from '../useCountdown';

/** If the service does not say how long to wait. Its limit is counted per minute. */
const DEFAULT_WAIT_S = 60;

const tooFast = (seconds: number) =>
  `You're commenting too fast, try again in ${seconds} s`;

interface Props {
  text: string;
  onChange: (text: string) => void;
  onPost: (text: string) => Promise<void>;
  /** Only if the login is over. The text then waits until the user is back. */
  onSignIn: (() => void) | undefined;
}

/** The text box for a new comment. The text stays until it is posted. */
export function CommentForm({ text, onChange, onPost, onSignIn }: Props) {
  const [posting, setPosting] = useState(false);
  const [problem, setProblem] = useState<string>();
  const [waitFrom, setWaitFrom] = useState(0);
  const [secondsLeft, startWaiting] = useCountdown();
  const counterId = useId();

  const trimmed = text.trim();
  // An emoji is one character, as in the comment service.
  const length = [...trimmed].length;
  const isTooLong = length > MAX_COMMENT_LENGTH;
  const canPost = length > 0 && !isTooLong && !posting && secondsLeft === 0;

  const submit = async (event: SubmitEvent) => {
    event.preventDefault();
    if (!canPost) {
      return;
    }
    setPosting(true);
    setProblem(undefined);
    try {
      await onPost(trimmed);
      onChange('');
    } catch (error) {
      if (error instanceof HttpError && error.status === 429) {
        const seconds = error.retryAfter ?? DEFAULT_WAIT_S;
        setWaitFrom(seconds);
        startWaiting(seconds);
      } else {
        console.error('Could not post the comment', error);
        setProblem('Could not post your comment. Please try again.');
      }
    } finally {
      setPosting(false);
    }
  };

  const keepTextOnEscape = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Escape' && text !== '') {
      // The page would close the panel, and the text would be lost.
      event.preventDefault();
      event.currentTarget.blur();
    }
  };

  return (
    <form className="comment-form" onSubmit={(event) => void submit(event)}>
      <textarea
        rows={3}
        placeholder="Write a comment"
        aria-label="Your comment"
        aria-describedby={counterId}
        aria-invalid={isTooLong}
        value={text}
        readOnly={posting || onSignIn !== undefined}
        onChange={(event) => onChange(event.target.value)}
        onKeyDown={keepTextOnEscape}
      />
      <div className="comment-form-foot">
        <span id={counterId} className={isTooLong ? 'is-too-long' : undefined}>
          {length}/{MAX_COMMENT_LENGTH}
        </span>
        {onSignIn ? (
          <button type="button" className="text-button" onClick={onSignIn}>
            Sign in to post
          </button>
        ) : (
          <button type="submit" className="text-button" disabled={!canPost}>
            {posting ? 'Posting…' : 'Post'}
          </button>
        )}
      </div>
      {secondsLeft > 0 && (
        <p className="comment-problem">
          {/* A screen reader says it once, not every second. */}
          <span className="visually-hidden" role="alert">
            {tooFast(waitFrom)}
          </span>
          <span aria-hidden="true">{tooFast(secondsLeft)}</span>
        </p>
      )}
      {/* Without a login, the message about it is enough. */}
      {problem && !onSignIn && (
        <p className="comment-problem" role="alert">
          {problem}
        </p>
      )}
    </form>
  );
}
