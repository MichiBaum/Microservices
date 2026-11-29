---
name: "spring-cloud-gateway"
description: "Expertise in Spring Cloud Gateway, Eureka service discovery, gateway metadata publishing, Resilience4j circuit breakers, and CORS/routing configuration. Use when working on gateway-service, registry-service, or spring-boot-starter-gateway-discovery."
---
# Spring Cloud Gateway & Service Discovery

## When to Use
- Modifying routes, filters, CORS, or Resilience4j settings in `gateway-service`.
- Working on Eureka registration/discovery in `registry-service`.
- Configuring service metadata publishing or sitemap generation via `spring-boot-starter-gateway-discovery`.

## Key Modules
- `gateway-service`: Central edge router (Undertow, virtual threads enabled, graceful shutdown, OpenFeign + HTTP/2 client, Resilience4j circuit breaker).
- `registry-service`: Eureka discovery server.
- `spring-boot-starter-gateway-discovery`: Auto-configuration (`GatewayDiscoveryPublisherAutoConfiguration`, `GatewaySitemapAutoConfiguration`) that publishes `GatewayServiceMetadata` to Eureka via `EurekaGatewayMetadataBeanPostProcessor` and exposes `/actuator` sitemap endpoints (`SitemapActuatorEndpoint`, `SitemapUrlProvider`).

## Configuration & Resilience Rules
- **CORS Patterns**: In `allowed-origin-patterns`, always use valid wildcard or explicit URL patterns (e.g., `http://michibaum.ch:*`), never shell-style brace expansion like `[80,4200]`.
- **Health Probes**: Keep `/actuator/health/readiness` and `/actuator/health/liveness` public in `public-endpoints` for Kubernetes and load-balancer health checks.
- **Timeouts & Circuit Breakers**: Configure explicit `connect-timeout`, `read-timeout`, and Resilience4j circuit breakers for downstream service routes so one slow service cannot exhaust gateway threads/connections.
- **Load Balancer Cache**: Respect `spring.cloud.loadbalancer` health-check and cache settings when debugging stale service instances.
- **ArchUnit & Starter Tests**: Maintain `ArchitectureUT` and unit tests in `spring-boot-starter-gateway-discovery` when changing metadata codecs or auto-configuration.
