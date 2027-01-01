# 13. Keycloak as identity provider

Date: 2027-01-01, updated 2027-01-01 (used by ADR 14 and ADR 15)

## Status

Accepted

## Context

Users will write comments and get notifications, so the application must know who they are. Some actions
need an administrator. Passwords, registration and protection against password guessing are easy to get
wrong, and several services must be able to trust the same login.

This step added only the identity provider. Since then, the comment service (ADR 14) and the website (ADR 15)
use it.

## Decision

### Keycloak with OAuth2 and OpenID Connect

Keycloak stores the users and does the login. The application never sees a password. OpenID Connect tells
the website who the user is, and OAuth2 gives it an access token for the services. The token is a signed
JWT, so each service checks it with the public keys of Keycloak, without a request per call and without a
shared session.

We rejected our own login with Spring Security, because we would have to build and protect all of this
ourselves. We rejected a cloud service such as Auth0, because the project must run on one machine without
an account.

Keycloak runs in development mode as part of the infrastructure, so it has no Compose profile. It uses its
own database `keycloak_db` (ADR 2). Its host port is 18081: the default port plus 10000 would be 18080,
which Kafka UI already has.

### The realm is a file

`infra/keycloak/nextresultai-realm.json` holds the realm, and Keycloak imports it at the start. So every
machine gets the same realm, and changes are reviewed like code. Keycloak imports it only if the realm does
not exist. Otherwise every restart would delete the registered users.

There are two roles: `user`, which every new user gets, and `admin`, which is for the website and gives no
rights in Keycloak. The users `marko` and `fan` have public passwords and exist only for local development.

### Authorization Code with PKCE

The website runs in the browser and cannot keep a secret, so `nextresultai-frontend` is a public client. It
may use only the Authorization Code flow with PKCE:

1. The website creates a random value and sends its SHA-256 hash with the user to the login page.
2. Keycloak sends the user back with a code that works once.
3. The website exchanges the code and the original value for the tokens.

A stolen code is useless without the original value. Keycloak refuses a login without PKCE or with the
method `plain`. The implicit flow is off, because it puts tokens into the URL. The direct grant is off,
because the website would handle the password itself. Keycloak redirects only to ports 5173 and 8080 of
`localhost`, where the website runs in development and in Docker.

### Token settings

| Setting | Value | Reason |
| --- | --- | --- |
| Access token | 5 minutes | Services do not ask Keycloak, so a stolen token or a removed role stays valid until it expires |
| SSO session | 8 hours | One login per day. The website gets new access tokens without a new login |
| Refresh token | works once | A stolen one is noticed when it is used a second time (ADR 15) |
| `aud` | `nextresultai-api` | Services accept only tokens that are meant for them |
| Roles | `user` and `admin` only | They are in `realm_access.roles` |

- The idle timeout of the session is 8 hours too. With the default of 30 minutes, a user who closes the
  page for an hour would have to log in again.
- Without the audience mapper, the token would not name our API. All services share one audience, because
  they belong to one application.
- The client has no full scope. Otherwise the token would also hold the roles of Keycloak's own account
  client, and the website could change the account of the user.

### One issuer for browser and containers

A service accepts a token only if its `iss` equals the configured issuer. Inside Docker, `localhost:18081`
is the container itself, and the browser does not know the name `keycloak`. Without a fixed name, the issuer
would depend on the address of the request.

`KC_HOSTNAME` is `http://localhost:18081`, so the issuer is always
`http://localhost:18081/realms/nextresultai`, whoever asks. The services will use two settings of Spring
Security:

| Setting | As a process | In Docker |
| --- | --- | --- |
| `issuer-uri`, compared with `iss` | `http://localhost:18081/realms/nextresultai` | the same |
| `jwk-set-uri`, to load the public keys | `http://localhost:18081/realms/nextresultai/protocol/openid-connect/certs` | `http://keycloak:8080/realms/nextresultai/protocol/openid-connect/certs` |

With both set, Spring does not open the issuer address, but still checks `iss`. Only the address of the keys
differs, and Compose can replace it with an environment variable like all others (ADR 11). A service must
also check `aud`, with the setting `audiences`.

We rejected an entry for `keycloak` in the hosts file, because every developer would have to change the
machine. We rejected a list of two accepted issuers, because it weakens the check. We rejected
`host.docker.internal`, because it does not exist on every Linux machine.

## Consequences

- A change in the realm file does not reach an existing realm. The realm must be deleted first, and with it
  its registered users. See the README.
- The administrator in `.env` is created only at the first start. Later changes are made in Keycloak.
- A changed `KEYCLOAK_PORT` also changes the issuer, so the services must then get the new one.
- A logout does not end an access token. It works for up to 5 more minutes.
- There is no mail server, so Keycloak does not verify addresses and cannot reset a password.
- Keycloak needs about 600 MB of memory, and its first start takes about a minute.
- The website keeps its tokens only in memory, and how it renews them is in ADR 15.
- This is not a production setup. That needs HTTPS, the `start` mode, other passwords, exact redirect
  addresses and no test users.
