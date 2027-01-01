package com.nextresultai.comment.domain;

import java.util.regex.Pattern;

/**
 * Id of a match with its provider, for example {@code sim:7}.
 *
 * <p>Only the format is checked. This service does not know which matches exist.
 */
public record MatchId(String value) {

    private static final Pattern FORMAT = Pattern.compile("[a-z0-9-]{1,30}:[A-Za-z0-9_-]{1,70}");

    public MatchId {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new InvalidInputException(
                    "'matchId' must be an id with its provider, for example sim:7");
        }
    }
}
