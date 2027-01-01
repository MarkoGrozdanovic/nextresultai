package com.nextresultai.comment.domain;

/**
 * The user who sends a request.
 *
 * @param id    id in Keycloak, which never changes
 * @param name  name to show next to a comment
 * @param admin whether the user may delete the comments of others
 */
public record User(String id, String name, boolean admin) {
}
