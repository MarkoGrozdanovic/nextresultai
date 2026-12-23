-- All ids start with the provider, for example 'api-football:42', because two providers can use
-- the same number for different teams or matches.

-- The current Elo rating of every team that has been seen. A team without a row has the start
-- rating.
CREATE TABLE team_ratings (
    team_id        text             PRIMARY KEY,
    sport          text             NOT NULL,
    name           text             NOT NULL,
    rating         double precision NOT NULL,
    matches_played integer          NOT NULL CHECK (matches_played >= 0)
);

CREATE INDEX team_ratings_top_idx ON team_ratings (sport, rating DESC);

-- One row per finished match whose result changed the ratings. The unique match_id makes the
-- update idempotent: a repeated event finds its row and changes nothing.
CREATE TABLE rating_updates (
    match_id           text             PRIMARY KEY,
    sport              text             NOT NULL,
    league_id          text             NOT NULL,
    home_team_id       text             NOT NULL,
    away_team_id       text             NOT NULL,
    home_score         integer          NOT NULL CHECK (home_score >= 0),
    away_score         integer          NOT NULL CHECK (away_score >= 0),
    home_rating_before double precision NOT NULL,
    away_rating_before double precision NOT NULL,
    -- What the home team gained. The away team lost the same.
    home_rating_change double precision NOT NULL,
    finished_at        timestamptz      NOT NULL
);

-- For the average total points of the last finished matches of a league.
CREATE INDEX rating_updates_league_idx ON rating_updates (league_id, finished_at DESC);

-- The prediction of every match, made once when the match is first seen.
CREATE TABLE predictions (
    match_id                  text             PRIMARY KEY,
    sport                     text             NOT NULL,
    home_rating               double precision NOT NULL,
    away_rating               double precision NOT NULL,
    home_win_probability      double precision NOT NULL,
    draw_probability          double precision NOT NULL,
    away_win_probability      double precision NOT NULL,
    expected_home_score       double precision NOT NULL,
    expected_away_score       double precision NOT NULL,
    most_likely_home_score    integer          NOT NULL,
    most_likely_away_score    integer          NOT NULL,
    model_version             text             NOT NULL,
    created_at                timestamptz      NOT NULL
);
