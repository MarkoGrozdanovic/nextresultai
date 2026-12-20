-- All ids start with the provider, for example 'api-football:39', because two providers can use
-- the same number for different leagues, teams or matches.

CREATE TABLE leagues (
    id      text PRIMARY KEY,
    name    text NOT NULL,
    country text NOT NULL
);

CREATE TABLE teams (
    id   text PRIMARY KEY,
    name text NOT NULL
);

CREATE TABLE matches (
    id            text        PRIMARY KEY,
    sport         text        NOT NULL,
    league_id     text        NOT NULL REFERENCES leagues (id),
    kickoff       timestamptz NOT NULL,
    home_team_id  text        NOT NULL REFERENCES teams (id),
    away_team_id  text        NOT NULL REFERENCES teams (id),
    home_score    integer,
    away_score    integer,
    status        text        NOT NULL,
    clock         text,
    -- Time of the last applied event. Events that are not newer are ignored.
    last_event_at timestamptz NOT NULL,

    CONSTRAINT scores_both_set_or_both_null CHECK ((home_score IS NULL) = (away_score IS NULL))
);

CREATE INDEX matches_kickoff_idx ON matches (kickoff);

-- Only a few matches are live at a time, so this index stays very small.
CREATE INDEX matches_live_idx ON matches (kickoff) WHERE status IN ('LIVE', 'HALFTIME');
