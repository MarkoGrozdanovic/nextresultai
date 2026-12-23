# 10. Prediction model

Date: 2026-12-23

## Status

Accepted

## Context

The website should show a prediction of every match before kickoff: the chances of a home win, a
draw and an away win, and an expected score. The only data the system has is the stream of match
events (ADR 3): teams, leagues and final scores. There is no history of players, shots or odds, and
nothing to train a machine learning model on. The model must be easy to explain, cheap to compute
and work from the first match on.

## Decision

A new `prediction-service` reads `match-events` and `fixture-events` as the consumer group
`prediction-service`. It rates every team with Elo and turns two ratings into a prediction, with a
Poisson model for football and a normal distribution for basketball. All constants are in
`ModelParameters`.

### Elo ratings

- Every team starts at 1500.
- Before a match, the home team's expected result is `1 / (1 + 10^(-(home + advantage - away) / 400))`,
  where a win counts 1, a draw 0.5 and a loss 0. The home advantage is 60 points in football and 100
  in basketball. A team rated 400 points higher has odds of ten to one.
- After the match, the home team gains `20 × (actual result - expected result)`, and the away team
  loses the same. So a surprising result moves the ratings more than an expected one, no change is
  larger than 20, and the average of all ratings stays at 1500.

Ratings are kept per team. The team id carries the provider prefix (`sim:39-arsenal`), like in the
match service. The key does not include the sport, which assumes that a provider never uses the same
team id in two sports.

### Football: Poisson

- The expected goals of equal teams are 1.45 for the home team and 1.15 for the away team. These
  base rates already contain the home advantage, so here the rating difference is without it.
- Every 100 points of difference multiply the expected goals of the stronger team by 1.2 and divide
  those of the weaker team by 1.2.
- Each team's goals follow a Poisson distribution with its expected goals. The model builds the
  matrix of all scores from 0-0 to 10-10, adds up the cells where the home team leads, the cells of
  a draw and the cells where the away team leads, and divides by the total of the matrix, so the
  three chances add up to exactly 1.
- The most likely score is the cell with the highest probability. Between equal teams it is 1-1.

With the factor 1.2, the expected result of the Poisson model stays within a few percent of the Elo
formula. If one were changed without the other, the ratings would learn from one model and the
predictions would show another. `FootballModelTest` checks that they agree.

### Basketball: normal distribution

- The expected winning margin of the home team is `(home + 100 - away) / 28` points.
- The real margin is normally distributed around it with a standard deviation of 12 points, so the
  chance of a home win is `Φ(margin / 12)`. There are no draws, because a tie goes to overtime.
- The expected total points is the average of the last 50 finished matches of the league, or 160
  if the league has none yet. Each team's expected score is half the total, plus or minus half the
  margin.
- The most likely score is the expected score rounded. If it rounds to a tie, the favorite gets one
  more point.

### One prediction per match

The first event of a match, whatever its type, creates its prediction from the current ratings. A
later event never changes it: a rescheduled match keeps its prediction, and the shown prediction is
the one that existed before the kickoff. Each prediction stores the ratings it used, the model
version `elo-poisson-v1` and the time it was made. The version covers the models of both sports and
must change whenever the pre-match model changes, but not for values that only the live model uses.

### Live predictions

While a match is in play, every event with a score and a clock recomputes the chances from the
pre-match prediction, the score and the share of the playing time that is left. The pre-match
prediction itself stays as it was.

- **Football**: the clock gives the minute. The playing time is 94 minutes: 90 of regular time and 4
  of expected added time (`FOOTBALL_ADDED_MINUTES`). `90+1'` is minute 91, so 3 minutes are left and
  a lead of one goal is likely to hold, but not certain. Added time of the first half does not count:
  `45+3'` and halftime are minute 45. The expected goals of the rest are the pre-match ones × the
  remaining share of the 94 minutes. While the match is in play, at least 1 minute is always left
  (`FOOTBALL_MIN_MINUTES_LEFT`), so a narrow lead is never certain before the final whistle. The
  final score is the current one plus a Poisson distribution of these goals.
- **Basketball**: the clock gives the time left in the period. A period has 12 minutes in the NBA and
  10 in every other league. The expected points of the rest are the pre-match ones × the remaining
  share, the current margin is added, and the standard deviation is `12 × √(remaining share)`. If the
  score is tied when regular time or an overtime ends, 5 more minutes are expected.
- **Finished**: the real result has the probability 1.

An event without a score or with an unknown clock gives no live prediction. `MATCH_STARTED` counts as
a status change, so the timeline begins at the kickoff.

**Timeline.** `prediction_snapshots` keeps the live predictions of a match. A score or status change
always adds a row. The clock alone adds one only if a probability moved by at least 2 percentage
points since the last row, so many small steps still add up. As in ADR 5, an event counts only if it
is newer than the last row. That ignores repeated events. It also keeps one row when a poll reports
several changes: they share the time and the match state, and the row names the first one as its
trigger. A goal seen together with the final whistle is therefore stored as `SCORE_CHANGED`, already
with the final result.

**Events.** Every stored snapshot is sent to `prediction-events` (key `matchId`, 6 partitions) as a
`PredictionEvent`. It has its own version and contract file and follows the rules of ADR 3. It is
published inside the database transaction, before the commit. If publishing fails, the row is rolled
back and both are repeated, so consumers can see an event twice but never miss a stored one. The
match id and `occurredAt` identify a repeated event. A broker that is down is a transient failure, so
`TransientFailures` now includes Kafka's retriable errors, in both services.

The model version stays `elo-poisson-v1`: it is stored only with pre-match predictions, and the live
model does not change them.

### Idempotent rating updates

The first event with the status `FINISHED` and a score changes the ratings. It is recorded in
`rating_updates`, whose primary key is the match id. A repeated event finds the row and changes
nothing. The prediction is made before the ratings change, so a match that is first seen when it is
already over is still predicted from the ratings before it.

The row, the two ratings and the prediction are written in one transaction. Both team rows are
locked in the order of their ids, so two transactions cannot wait for each other. Reliability is the
same as in the match service (ADR 5): the offset is committed after the transaction, transient
failures are retried without limit, and permanent ones go to `<topic>.DLT` after 3 retries. Both
services write to the same dead-letter topics. The header `kafka_dlt-original-consumer-group` shows
which one failed.

### REST API

- `GET /api/predictions?matchIds=a,b,c`: the latest prediction of up to 100 matches, for lists on the
  website. It is the live one if there is one, otherwise the pre-match one with `occurredAt` null. The
  order is that of the ids. Unknown ids are left out, because one new match must not break the whole
  list. More than 100 ids are a 400, which keeps the query and the URL short.
- `GET /api/predictions/{matchId}`: probabilities, expected score, most likely score, the ratings
  used, the model version and the creation time of the pre-match prediction. `live` holds the latest
  live prediction, or null before the match starts. 404 as a problem detail if the match is unknown.
- `GET /api/predictions/{matchId}/timeline`: all snapshots of the match, oldest first. Empty before
  the match starts, 404 if it is unknown.
- `GET /api/ratings?sport=&limit=20`: the highest rated teams, best first. Without `sport`, all
  sports. `limit` is from 1 to 100.

### Rejected options

- **A machine learning model**: there are no features to learn from beyond the final scores, and it
  could not be explained in a few sentences.
- **Using bookmaker odds**: odds are information only on this site (CLAUDE.md), and a prediction
  that copies them adds nothing.
- **An outbox table for `prediction-events`**: it would publish only after the commit, but it needs
  another table and a job, and consumers must handle repeated events anyway.
- **Recomputing predictions until kickoff**: the prediction would change while visitors look at it,
  and it would no longer show what the model knew before the match.

## Consequences

- The model needs no training and works from the first match, but at the start every team is 1500
  and every match gets the same prediction. Ratings become useful after a few dozen matches per
  team.
- Reading the topics from the start rebuilds the same ratings. Kafka keeps events for 7 days, so a
  new database learns only from that week.
- An event that arrives late changes the ratings in the order of arrival, not of the matches.
- Known limits of the model:
  - Elo ignores the margin of victory: a 5-0 counts the same as a 1-0.
  - The Poisson model treats the goals of both teams as independent, so it predicts slightly too
    few draws, especially 0-0.
  - The football base rates are the same for every league, although some leagues score more.
  - Ratings do not move back towards the average between seasons, and transfers, injuries and rest
    days are not known.
  - A score corrected after the final whistle does not change the ratings again.
  - The added time is always taken as 4 minutes, because the events do not carry the real one. From
    `90+3'` on the model always sees 1 minute left, however long the match goes on.
  - The live model knows only score and time: no red cards, possession or fouls, and football teams
    do not score more often when they are behind.
  - A team id shared by two sports of one provider would mix their ratings.
- In basketball almost every poll brings a new score, so its timelines are longer than in football,
  up to one row per basket with a fast provider.
- Publishing keeps the transaction open, for up to 10 seconds if the broker does not answer. With
  one event at a time this blocks nothing else.
- Every value in `ModelParameters` can be tuned later, for example against the stored predictions
  and results, but a change of the pre-match model needs a new model version.
