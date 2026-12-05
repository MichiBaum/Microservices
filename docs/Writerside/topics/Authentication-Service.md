# Authentication Service

The Authentication Service is a microservice built with Kotlin and Spring Boot that handles user authentication and authorization for the entire microservices architecture. It provides secure access to protected resources across all services.

## Key Features

- **User Authentication**: Verifies user identities through username/password, OAuth, or other authentication methods.
- **Token Management**: Issues, validates, and refreshes JWT (JSON Web Tokens) or other authentication tokens.
- **Authorization**: Manages user roles and permissions to control access to resources.
- **User Registration**: Handles the creation of new user accounts.
- **Password Management**: Manages password resets, changes, and security policies.

## Integration with Other Services

The Authentication Service integrates with other microservices through:

- The authentication-library, which provides common authentication functionality
- The spring-boot-starter-authentication, which simplifies integration with Spring Boot applications
- RESTful APIs for authentication and user management

## Credential Verification & Token Issuance

- **Local Authority**: User credentials (`username` and `password_hash`) are stored and verified exclusively within `authentication-service` (`user_credentials` table).
- **Decoupled Permissions**: Upon successful local password verification or refresh token rotation, user permissions are fetched from `usermanagement-service` via `UsermanagementClient.getUserDetailsById`. If the user profile is missing in `usermanagement-service`, authentication safely returns HTTP 401 Unauthorized.
- **Timing Attack Mitigation**: When no user credentials exist for a requested username, a dummy BCrypt comparison is executed against a constant precomputed hash to prevent username enumeration timing oracles.
- **Dual-Token Issuance**:
  - `POST /api/basic-authentication/authenticate` issues a short-lived **access token** (`token_type = "access"`, default `15m`) containing resolved permissions, and a long-lived **refresh token** (`token_type = "refresh"`, default `30d`) identified by `jti` without embedded permissions.
  - Only the SHA-256 hash (`token_hash`) of each refresh token is stored in the `refresh_token` table (`authentication-db`); raw JWT strings are never persisted in the database.
- **Refresh Rotation & Reuse Detection**:
  - `POST /api/auth/refresh` validates the refresh token signature, expiration, `token_type`, and database hash, rotates the refresh token within its `family_id`, and returns a fresh `{ username, accessToken, refreshToken }` pair.
  - Replay of an already-rotated refresh token outside the `10s` multi-tab grace window (`authentication.jwt.refresh-reuse-grace-period`) revokes the entire token family immediately; concurrent requests within the grace window walk the `replaced_by_id` chain up to 5 hops and emit strictly monotonic `iat_ms` claims.
- **Session Revocation**:
  - `POST /api/auth/logout` revokes the token family associated with the submitted `refreshToken` (`204 No Content`).
  - `POST /api/basic-authentication/change-password` revokes all active refresh tokens belonging to the user upon password update.
  - A scheduled cleanup job (`RefreshTokenService.cleanupExpiredTokens`) purges expired `refresh_token` rows hourly.

## Configuration (`authentication.jwt.*`)

| Property | Default | Description |
|----------|---------|-------------|
| `authentication.jwt.access-token-expiration` | `15m` | Lifetime of user access tokens |
| `authentication.jwt.refresh-token-expiration` | `30d` | Lifetime of rotating refresh tokens |
| `authentication.jwt.internal-token-expiration` | `5m` | Lifetime of internal service tokens |
| `authentication.jwt.refresh-reuse-grace-period` | `10s` | Multi-tab rotation grace period before reuse triggers family revocation |
| `authentication.jwt.public-key-base64` | *(empty)* | Base64 X.509 RSA public key (`AUTHENTICATION_JWT_PUBLIC_KEY_BASE64` in Kubernetes; must be paired with `private-key-base64` so 30-day refresh tokens survive pod restarts) |
| `authentication.jwt.private-key-base64` | *(empty)* | Base64 PKCS#8 RSA private key (`AUTHENTICATION_JWT_PRIVATE_KEY_BASE64` in Kubernetes; if both keys are blank, an ephemeral 4096-bit keypair is generated with a startup warning) |

### Generating JWT RSA Keypairs

`KeysGenerator` expects a matching RSA keypair (`>= 2048` bits; `4096` bits recommended) encoded as:
- **Public key (`public-key-base64`)**: X.509 `SubjectPublicKeyInfo` (DER, Base64-encoded)
- **Private key (`private-key-base64`)**: PKCS#8 `PrivateKeyInfo` (DER, Base64-encoded)

> Both single-line Base64 strings and multi-line PEM strings (`-----BEGIN PUBLIC KEY-----` / `-----BEGIN PRIVATE KEY-----`) are accepted. Single-line Base64 without PEM headers is recommended for YAML configuration and Kubernetes secrets. Use `openssl genpkey` rather than legacy `openssl genrsa` so the private key is emitted in PKCS#8 format.

#### Option 1: OpenSSL (Linux / macOS / WSL / Git Bash)

```Bash
# 1. Generate a 4096-bit RSA PKCS#8 private key in DER format
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:4096 -outform DER -out jwt-private.der

# 2. Derive the matching X.509 public key in DER format
openssl pkey -in jwt-private.der -inform DER -pubout -outform DER -out jwt-public.der

# 3. Print single-line Base64 values
echo "AUTHENTICATION_JWT_PUBLIC_KEY_BASE64=$(base64 < jwt-public.der | tr -d '\r\n')"
echo "AUTHENTICATION_JWT_PRIVATE_KEY_BASE64=$(base64 < jwt-private.der | tr -d '\r\n')"

# 4. Remove temporary key files
rm -f jwt-private.der jwt-public.der
```

#### Option 2: Java `jshell` (Windows PowerShell)

Using the project's JDK without installing OpenSSL:

```PowerShell
@'
var kpg = java.security.KeyPairGenerator.getInstance("RSA");
kpg.initialize(4096);
var kp = kpg.generateKeyPair();
System.out.println("PUBLIC=" + java.util.Base64.getEncoder().encodeToString(kp.getPublic().getEncoded()));
System.out.println("PRIVATE=" + java.util.Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()));
/exit
'@ | Out-File -Encoding ascii "$env:TEMP\gen-jwt-keys.jsh"
jshell -q "$env:TEMP\gen-jwt-keys.jsh"
Remove-Item "$env:TEMP\gen-jwt-keys.jsh"
```

#### Option 3: Java `jshell` (Linux / macOS / WSL)

```Bash
jshell -q <<'EOF'
var kpg = java.security.KeyPairGenerator.getInstance("RSA");
kpg.initialize(4096);
var kp = kpg.generateKeyPair();
System.out.println("PUBLIC=" + java.util.Base64.getEncoder().encodeToString(kp.getPublic().getEncoded()));
System.out.println("PRIVATE=" + java.util.Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()));
/exit
EOF
```

#### Where to Configure the Generated Keys

1. **Local Development** (`authentication-service/src/main/resources/application-dev.yml`):
   ```yaml
   authentication:
     jwt:
       public-key-base64: "<PUBLIC>"
       private-key-base64: "<PRIVATE>"
   ```
2. **Kubernetes** (`kubernetes/secrets/secrets.yaml` in `Secret/microservices-secrets`):
   ```yaml
   stringData:
     AUTHENTICATION_JWT_PUBLIC_KEY_BASE64: "<PUBLIC>"
     AUTHENTICATION_JWT_PRIVATE_KEY_BASE64: "<PRIVATE>"
   ```

Downstream microservices fetch the active RSA public key dynamically from `authentication-service` (`GET /api/auth/public-key` via `AuthenticationClient`), so the keypair only needs to be configured on `authentication-service`. Rotating the keypair invalidates previously issued access and refresh tokens, requiring users to sign in again.

## Security Measures

- Secure password storage using BCrypt hashing and SHA-256 hashing for persisted refresh tokens
- Token-type confusion prevention (`token_type` claim enforcement across all services)
- Refresh token rotation with family-wide compromise revocation
- Protection against common security threats (CSRF, XSS, timing attacks)

## Technologies

- Kotlin
- Spring Boot
- Spring Security
- MariaDB & Flyway (`user_credentials`, `refresh_token`, `authentication_attempt`)
- RSA256 JWT (`java-jwt`) for token-based authentication
- Docker for containerization
