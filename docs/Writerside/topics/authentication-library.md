# Authentication library

Shared library providing JWT verification (`JwsValidator`, `JwsWrapper`, `JwtClaimConstants`), Spring Security authentication converters (`JwtAuthenticationConverter`), and servlet request filtering (`ServletAuthenticationFilter`). Pair with [spring-boot-starter-authentication](spring-boot-starter-authentication.md) for auto-configuration.

## Key Capabilities

- **Token Type Enforcement**: `JwsValidator` and `JwtAuthenticationConverter` inspect the `token_type` claim via `JwsWrapper.getTokenTypeOrNull()` and reject refresh tokens (`token_type == "refresh"`) so they can never be used as bearer authorization tokens against APIs or `gateway-service`.
- **Null-Safe Claims & Single-Pass Decoding**: `JwsWrapper` decodes the JWT once per request and exposes `getJwtIdOrNull()` (`jti`), `getTokenTypeOrNull()` (`token_type`), and `getIssuedAtMillisOrNull()` (`iat_ms`).
- **Public & Gateway Pass-Through Resilience**: When configured with `PublicEndpointResolver` (discovering `@PublicEndpoint` on both controller methods and implemented interfaces like `AuthenticationEndpoints`) or `ignoreFailureMatcher` (used by `gateway-service` for non-actuator routes), `ServletAuthenticationFilter` clears the `SecurityContext` and proceeds unauthenticated instead of failing with `401` when stale headers or cookies are present.