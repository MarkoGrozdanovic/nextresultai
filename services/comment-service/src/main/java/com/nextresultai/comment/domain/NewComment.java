package com.nextresultai.comment.domain;

import java.time.Instant;

/**
 * A valid comment that is not stored yet, so it has no id.
 *
 * <p>The text is plain text and is kept as the user wrote it, without the spaces around it. It is
 * not escaped: whoever shows it must treat it as text, never as HTML.
 */
public record NewComment(MatchId matchId, User author, String text, Instant createdAt) {

    /** Counted in Unicode characters, so an emoji is one and not two. */
    public static final int MAX_LENGTH = 500;

    public NewComment {
        text = text == null ? "" : text.strip();
        int length = text.codePointCount(0, text.length());
        if (length < 1 || length > MAX_LENGTH) {
            throw new InvalidInputException("'text' must have 1 to " + MAX_LENGTH
                    + " characters, but had " + length);
        }
        if (text.codePoints().anyMatch(NewComment::isForbidden)) {
            throw new InvalidInputException("'text' must not contain control characters");
        }
    }

    /** PostgreSQL cannot store the character 0 or half of a surrogate pair. */
    private static boolean isForbidden(int character) {
        return switch (Character.getType(character)) {
            case Character.CONTROL -> character != '\n' && character != '\r' && character != '\t';
            case Character.SURROGATE -> true;
            default -> false;
        };
    }
}
