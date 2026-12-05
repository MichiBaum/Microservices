# Authentication

Authentication across the microservices ecosystem uses a **dual-token JWT architecture** signed with RSA256 (`authentication-service` private key, verified via `/api/getAuthDetails` across downstream microservices).

## Token Types & Lifetimes

| Token Type | Claim `token_type` | Default TTL | Purpose | Stored In |
|------------|--------------------|-------------|---------|-----------|
| **Access Token** | `access` | `15m` | Authorizes user API calls; embeds `userId` and `permissions` claims | `localStorage` (`Authentication`), optional admin subdomain cookie |
| **Refresh Token** | `refresh` | `30d` | Obtains a rotated token pair via `POST /api/auth/refresh`; carries `jti`, `userId`, and monotonic `iat_ms` (no `permissions`) | `localStorage` (`RefreshToken`) + SHA-256 hash in `authentication-db` |
| **Service Token** | `service` | `5m` | Short-lived internal service-to-service authorization | In-memory only |

## Authentication & Rotation Flow

1. **Login (`POST /api/basic-authentication/authenticate`)**:
   - Verifies credentials against `user_credentials`, resolves current permissions from `usermanagement-service`, and returns `{ username, accessToken, refreshToken }`.
   - Persists a `refresh_token` record keyed by `jti` storing only a SHA-256 `token_hash` (never raw JWT strings).
2. **Authorized Requests**:
   - Downstream services and `gateway-service` validate the `Authorization: Bearer` header via `JwsValidator` and explicitly reject any token with `token_type == "refresh"`.
3. **Silent Refresh & Rotation (`POST /api/auth/refresh`)**:
   - Verifies RSA256 signature, expiration, `token_type == "refresh"`, and constant-time SHA-256 hash match in `authentication-db`.
   - Rotates the refresh token in a shared `family_id`, reloads fresh user permissions from `usermanagement-service`, and issues a new `accessToken` + `refreshToken`.
   - Includes a configurable `10s` grace window (`authentication.jwt.refresh-reuse-grace-period`) for concurrent multi-tab requests; replay outside the grace window revokes the entire token family.
4. **Revocation**:
   - **Logout (`POST /api/auth/logout`)**: Revokes the active refresh token family (`204 No Content`, idempotent).
   - **Password Change (`POST /api/basic-authentication/change-password`)**: Updates the password hash and revokes all active refresh tokens for the user.

## References

- [Authentication Service](Authentication-Service.md)
- [Authentication Library](authentication-library.md)
- https://docs.spring.io/spring-security/reference/servlet/authentication/architecture.html
- https://docs.spring.io/spring-security/reference/servlet/index.html