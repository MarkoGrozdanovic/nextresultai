package com.nextresultai.events;

/**
 * The league data that an event needs to identify and display a league.
 *
 * @param id      league id, required
 * @param name    display name, required
 * @param country country of the league, required; international competitions use a value such as
 *                {@code "World"}
 */
public record LeagueRef(String id, String name, String country) {

    public LeagueRef {
        Require.notBlank(id, "league id");
        Require.notBlank(name, "league name");
        Require.notBlank(country, "league country");
    }
}
