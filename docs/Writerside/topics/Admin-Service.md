# Admin Service

The Admin Service is a microservice built with Kotlin and Spring Boot that provides administrative functionality for managing and monitoring the entire microservices ecosystem. It offers a centralized interface for administrators to configure, monitor, and maintain the system.

## Key Features

- **Service Monitoring**: Tracks the health, performance, and status of all microservices.
- **Kubernetes Cluster Inspection**: Communicates with the Kubernetes API Server to inspect running Pods and Services.
- **Configuration Management**: Provides interfaces for updating service configurations.
- **User Administration**: Manages administrative users and their permissions.
- **System Metrics**: Collects and displays metrics about system performance and usage.
- **Logging and Auditing**: Centralizes logs and audit trails from all services.
- **Alerting**: Sends notifications when issues are detected.
- **Deployment Management**: Facilitates deployment and updates of services.

## Kubernetes Integration

The Admin Service directly integrates with the Kubernetes API Server using `spring-cloud-starter-kubernetes-fabric8` to provide real-time cluster state visibility.

### REST Endpoints
- `GET /api/k8s/pods`: Returns a list of active Pods in the target namespace, including metadata such as pod status, pod IP, node name, creation timestamp, and container lists.
- `GET /api/k8s/services`: Returns a list of active Services in the target namespace, including service type, cluster IP, port configurations, and selectors.

Both endpoints require authentication and authorization with the `ADMIN_SERVICE` permission.

### RBAC Configuration

To interact with the Kubernetes API Server securely, `admin-service` uses a dedicated Role-Based Access Control (RBAC) setup defined in `kubernetes/microservices/admin-service-rbac.yaml`:

- **ServiceAccount** (`admin-service-sa`): Assigned to the `admin-service` Pod deployment (`serviceAccountName: admin-service-sa`).
- **Role** (`admin-service-role`): Defines namespace-scoped permissions in the `microservices` namespace. Grants `get`, `list`, `watch`, `create`, and `delete` verbs on core resources (`pods`, `services`) and `apps` resources (`deployments`).
- **RoleBinding** (`admin-service-rolebinding`): Binds `admin-service-sa` to `admin-service-role` within the `microservices` namespace.

**Purpose**: Enforces least privilege security containment by restricting `admin-service` privileges strictly to the target `microservices` namespace, preventing unauthorized cluster-wide administrative operations while enabling necessary monitoring capabilities.

## Hosttech DNS Integration

The Admin Service integrates with the Hosttech DNS API v1 (`https://api.ns1.hosttech.eu`) via Spring `RestClient` with per-request `Bearer` authentication and Micrometer/OpenTelemetry client tracing, allowing multiple users with `ADMIN_SERVICE` permission to inspect their own DNS zones and clean up stale Let's Encrypt `_acme-challenge` TXT records without storing credentials in a database or exposing tokens in URLs.

### Per-User In-Memory Encrypted Token Store
- **Encryption**: User-submitted Hosttech Personal Access Tokens are encrypted in memory using `AES/GCM/NoPadding` (256-bit key, random 12-byte IV per encryption, 128-bit authentication tag) with the authenticated JWT `userId` bound as Additional Authenticated Data (AAD).
- **Ephemeral Lifecycle**: Ciphertext entries are held in a bounded Caffeine cache (`hosttech.token-store.max-users`, default `100`) with sliding idle expiration (`hosttech.token-store.ttl`, default `8h`). By default, a fresh random 256-bit key is generated at startup (`hosttech.token-store.encryption-key-base64` can optionally be set via secret environment variable).
- **Live Verification**: When saving a token (`PUT /api/hosttech/token`), `admin-service` verifies the token against Hosttech's `GET /api/user/v1/me` endpoint before storing it.
- **Bounded Concurrent Cleanup**: ACME cleanup scans zones concurrently on virtual threads bounded by `hosttech.api.max-concurrency` (default `5`) with explicit HTTP timeouts (`hosttech.api.connect-timeout=5s`, `hosttech.api.read-timeout=10s`), isolating transient per-zone errors and treating `404 Not Found` on record deletion idempotently.

### REST Endpoints
All endpoints require JWT authentication with the `ADMIN_SERVICE` permission:
- `GET /api/hosttech/token/status`: Returns `{ "configured": boolean }` indicating whether the current `userId` has an active encrypted Hosttech token in memory.
- `PUT /api/hosttech/token`: Accepts `{ "token": "<PAT>" }` in the JSON body, verifies it against `/api/user/v1/me`, encrypts it in memory (`204 No Content`), or returns `400 Bad Request` (`INVALID_HOSTTECH_TOKEN`) / `502 Bad Gateway` (`HOSTTECH_UPSTREAM_ERROR`).
- `DELETE /api/hosttech/token`: Immediately evicts the current user's encrypted token from memory (`204 No Content`).
- `GET /api/hosttech/zones`: Decrypts the current user's token for the request scope and returns all Hosttech DNS zones (`428 Precondition Required` if no token is configured).
- `POST /api/hosttech/remove-acme-challenge-records`: Best-effort removes `_acme-challenge` and `_acme-challenge.*` TXT records across all zones belonging to the current user and returns `200 OK` with `{ "scannedZones": number, "deletedRecords": number, "failedZones": string[] }`.

## Administrative Dashboard

The Admin Service provides a web-based dashboard that offers:

- Visual representation of system health and metrics
- User-friendly interfaces for common administrative tasks
- Access to logs and audit trails
- Configuration management tools
- User and permission management

## Integration with Other Services

- Communicates with all microservices for monitoring and management
- Integrates with the Kubernetes API Server for workload inspection
- Integrates with the Registry Service for service discovery
- Works with the Authentication Service for admin authentication and authorization

## Security

- Strict access controls for administrative functions
- Role-based permissions for different administrative tasks
- Secure communication with other services
- Namespace-scoped RBAC permissions for Kubernetes API interactions
- Audit logging of all administrative actions

## Technologies

- Kotlin
- Spring Boot
- Spring Cloud Kubernetes (Fabric8)
- Spring Boot Admin or similar monitoring tools
- RESTful APIs
- Docker for containerization
- Kubernetes RBAC
