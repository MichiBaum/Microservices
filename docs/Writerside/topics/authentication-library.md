# Authentication library

Shared library providing JWT verification (`JwsValidator`, `JwsWrapper`), Spring Security authentication converters (`JwtAuthenticationConverter`), and servlet/reactive request filters (`ServletAuthenticationFilter`, `ReactiveAuthenticationFilter`). Pair with [spring-boot-starter-authentication](spring-boot-starter-authentication.md) for auto-configuration.

## Key Capabilities

- **Token Type Enforcement**: `JwsValidator` and `JwtAuthenticationConverter` inspect the `token_type` claim via `JwsWrapper.getTokenTypeOrNull()` and reject refresh tokens (`token_type == "refresh"`) so they can never be used as bearer authorization tokens against APIs or `gateway-service`.
- **Null-Safe Claims**: `JwsWrapper` safely handles tokens without a `permissions` claim and exposes `getJwtIdOrNull()` (`jti`) and `getTokenTypeOrNull()` (`token_type`).
- **Public Endpoint Resilience**: When configured with `PublicEndpointResolver`, `ServletAuthenticationFilter` clears the `SecurityContext` and allows `@PublicEndpoint` requests (such as `/api/auth/refresh`, `/api/auth/logout`, `/api/basic-authentication/authenticate`, and `/api/register`) to proceed unauthenticated even if a client sends an expired or malformed `Authorization` header or `Authentication` cookie.