# 14. Comment service

Date: 2027-01-01, updated 2027-01-01 (comments on the website)

## Status

Accepted

## Context

Users should be able to comment on matches. This is the first service that accepts data from users, so it
is also the first that must know who sends a request. Keycloak (ADR 13) issues the tokens. Comments must be
protected against floods, and other services must learn about them, for example to show them live.

## Decision

A new `comment-service` stores the comments in its own database `comment_db` and offers them at
`/api/comments`. Everyone may read. Writing and deleting need an access token.

### Every service checks the token itself

Spring Security checks the signature with the public keys of Keycloak, the lifetime, `iss` and `aud`. Two
validators of our own require `sub` and `preferred_username`, because a comment without an author cannot be
stored. `KeycloakRoles` turns `realm_access.roles` into `ROLE_user` and `ROLE_admin`.

- There are no sessions and no cookies. A browser never sends the token by itself, so CSRF protection is
  not needed. CORS is not needed either, because the browser sees only one origin (ADR 11).
- Every path that is not listed in `SecurityConfiguration` is refused.
- The filters decide by role. Whether a user is the author is a rule of the domain, in `Comment`.
- The author always comes from the token. An author in the request is ignored.
- The author is known by `sub`, because a name can change or be given to somebody else. The name is stored
  too, as it was when the comment was written, so that the list needs no request to Keycloak.

We rejected a check only in the planned API gateway: a request that reaches a service on another way would
then be trusted.

### Text is stored as it was written

A comment has 1 to 500 Unicode characters after the trim. Control characters except tabs and line breaks
are refused. HTML is not escaped or removed, because only the page that shows the text knows what is
dangerous there. The frontend must show it as text, never as HTML.

### Deleting hides the text

The row stays, so the list keeps its order and can show "deleted". The API and the event no longer have the
text. Deleting a comment twice is not an error and publishes only one event.

### The id is the cursor

The list is sorted by id, newest first, and the next page starts below the last id. With page numbers, a new
comment would move all others, and the reader would see one twice. The id is a number from the database. It
shows roughly how many comments exist, which is not a secret here.

### Rate limit in Redis

A user may write 5 comments per minute. A small script in Redis keeps the times of the last 5 comments of
each user and compares the oldest with the current time. Redis runs it as one step, so many requests at the
same time cannot pass together, also with several instances of the service. An answer with status 429 has
the header `Retry-After`.

We rejected a counter per minute, because it allows 10 comments within seconds around the change of the
minute. If Redis is down, the comment is allowed and a warning is logged: for a short time, writing without a
limit is better than not writing at all.

### Events before the commit

Each new or deleted comment is published as a `CommentEvent` to `comment-events`, with the match id as the
key. As in the prediction service (ADR 10), it is published inside the transaction: if Kafka does not
confirm it within about 5 seconds, the change is rolled back and the user gets a 503. So no stored change is
missing in Kafka. We rejected an outbox table, which would keep comments possible without Kafka, because it
needs a second process and more code than this service has now.

## Consequences

- If the commit fails after the event, or Kafka confirms too late, consumers see an event of a change that
  was not stored. A repeated request can also give a second event. Consumers must accept both.
- The service does not know which matches exist. It checks only the format of the id, so a user can comment
  on a match that does not exist. Nobody sees such a comment.
- The text of a deleted comment stays in the database, and in Kafka until the topic drops the message. A
  request to erase personal data needs more than this.
- A removed role or a blocked user can still write until the token expires, at most 5 minutes (ADR 13).
- A request with an invalid or expired token gets a 401, also for the public list. The website reads
  without one (ADR 15).
- The public keys are loaded with the first token and kept in memory. If Keycloak is down at that moment,
  requests with a token fail. Reading without a token always works.
- The list shows the `sub` of each author, so that the website can offer the delete button to the author. It
  is a random id without rights.
- The live gateway forwards `comment-events` to the browsers (ADR 8).
