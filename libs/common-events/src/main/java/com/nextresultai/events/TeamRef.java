package com.nextresultai.events;

/**
 * The team data that an event needs to identify and display a team.
 *
 * @param id   team id, required
 * @param name display name, required
 */
public record TeamRef(String id, String name) {

    public TeamRef {
        Require.notBlank(id, "team id");
        Require.notBlank(name, "team name");
    }
}
