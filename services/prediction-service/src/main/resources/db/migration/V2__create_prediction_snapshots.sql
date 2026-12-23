-- The timeline of the live prediction of every match. A row is added on a score or status change,
-- or when the clock alone has moved a probability far enough.
CREATE TABLE prediction_snapshots (
    id                     bigint           GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    match_id               text             NOT NULL REFERENCES predictions (match_id),
    -- Time and type of the match event that caused the snapshot.
    occurred_at            timestamptz      NOT NULL,
    trigger_type           text             NOT NULL,
    home_win_probability   double precision NOT NULL,
    draw_probability       double precision NOT NULL,
    away_win_probability   double precision NOT NULL,
    expected_home_score    double precision NOT NULL,
    expected_away_score    double precision NOT NULL,
    most_likely_home_score integer          NOT NULL,
    most_likely_away_score integer          NOT NULL,
    -- A repeated event cannot add a second row. The index also serves the timeline queries.
    UNIQUE (match_id, occurred_at)
);
