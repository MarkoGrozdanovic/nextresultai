# 15. Login and comments in the website

Date: 2027-01-01

## Status

Accepted

## Context

Keycloak issues tokens (ADR 13) and the comment service stores comments (ADR 14), but the website used
neither. Visitors should log in, write comments, and see the comments of others at once. ADR 13 left one
question open: where the website keeps its tokens, and if each refresh token may be used only once.

## Decision

### oidc-client-ts for the protocol

The website uses `oidc-client-ts` for Authorization Code with PKCE, the renewal and the logout. This code
is easy to get wrong, and the library works with every OpenID Connect server. We rejected `keycloak-js`,
which works only with Keycloak, and `react-oidc-context`, because `useAuth` is only a few lines. The roles
are only in the access token, which `jwt-decode` reads. The page uses them to decide which buttons it shows.
The comment service checks the token itself.

Only `src/auth.ts` knows the library and the tokens. Other code calls `withToken`, which gives the token to
one request.

### Tokens only in memory

The tokens are in a JavaScript variable, never in `localStorage` or `sessionStorage`. So nothing on disk can
be stolen, and a closed tab forgets them. Code of an attacker inside the page could still use them while the
page is open. That is why comments are always shown as text.

`sessionStorage` has the PKCE value and the state of the page (day, filter, search, open match, text of an
unfinished comment) only while the visitor is on the login page. Both are needed after the way back and are then removed.

A reload loses the tokens, but Keycloak still knows the login for up to 8 hours. At every start, the page
asks it in a hidden frame with `prompt=none`. Keycloak answers with a new code or with `login_required`, and
never shows a page. We rejected storing the refresh token, which would be simpler but could be stolen.

### Renewal

- The page renews the access token with the refresh token about one minute before it expires.
- If a service still answers 401, for example after the computer was asleep, `withToken` renews the token
  once and sends the request once more.
- If a renewal fails, the page tries once more, and after that it asks the user to sign in again. The text of
  an unfinished comment stays in the box, also on the way to the login page and back.

### Each refresh token works once

The realm has `revokeRefreshToken` with `refreshTokenMaxReuse` 0, as the security guide for OAuth (RFC 9700)
recommends for clients without a secret. Every renewal gives a new refresh token. If an old one is used again,
Keycloak cannot know who is the thief, so it refuses all refresh tokens that the website has for this login,
in every tab. The login in Keycloak itself stays. We tested this with Keycloak 26.8. It has two effects:

- The page must never send the same refresh token twice. So the automatic renewal of the library is off, and
  `auth.ts` renews the token itself. A renewal before the expiry and one after a 401 share one request.
- The second attempt never repeats the refresh token, because Keycloak may have used it although its answer got
  lost. It uses the hidden frame instead, like a reload. So a lost answer, or a reused token in another tab,
  does not disturb the user. If Keycloak did not answer at all, the page waits 2 seconds first.

Tabs do not disturb each other, because each has its own chain of refresh tokens. We rejected allowing one
reuse (`refreshTokenMaxReuse` 1), because a thief could then use a token too.

### Comments

- The list is loaded without a token. The comment service refuses an expired token even for public reads.
- The panel subscribes to `/topic/comments/{matchId}` on the connection that already carries the scores, and
  only while it is open. The live gateway forwards each `CommentEvent` unchanged (ADR 8).
- The same comment can arrive three times: as the answer to the own request, as an event and in a page of the
  list. `comments.ts` merges them by id, sorts by id, and never brings back a deleted comment.
- The newest page is loaded again after every reconnect, and the list starts again from there. Otherwise, a
  comment between it and the older pages could be missing without a sign.
- React writes the text as text. Line breaks are kept with CSS.
- After a 429, the page counts down the seconds from `Retry-After`, and the text stays in the box.

## Consequences

- Every page load sends requests to Keycloak, also for visitors without an account. If Keycloak is down, the
  website works as before, but nobody can log in.
- The hidden frame needs the cookie of Keycloak. Browsers send it only if the website and Keycloak have the
  same site, such as `example.com` and `id.example.com`. Otherwise, a reload or a failed renewal asks for a
  click on "Sign in", without the password.
- The visitor sees no matches while the page exchanges the code after a login, usually for some 100 ms.
- If Keycloak is down for longer than the two attempts, users are asked to sign in again, although their login
  there may still be valid. They then need only a click.
- A logout in one tab reaches the other tabs only with their next renewal, at most 5 minutes later.
- Vite writes the address of Keycloak into the files. An image for another address needs a new build with the
  build arguments `VITE_KEYCLOAK_URL` and `VITE_KEYCLOAK_CLIENT_ID`.
- Without a live connection, new comments of others appear only after the reconnect.
- The types in `src/api/comments.ts` and `CommentEvent` in `src/api/live.ts` are written by hand, and no test
  finds a difference.
