# Spring Boot Starter Gateway Discovery

The `spring-boot-starter-gateway-discovery` module enables Spring Boot microservices to self-publish their routing, Resilience4j circuit breaker overrides, host-scoped CORS rules, `robots.txt` directives, and static/dynamic `sitemap.xml` URLs to `registry-service` via Eureka instance metadata.

## Features

- **Eureka Metadata Publishing**: Serializes `gateway.publish.*` configuration into Eureka metadata consumed dynamically by `gateway-service`.
- **Dynamic Sitemap Endpoint**: Automatically registers `GET /actuator/sitemap` (secured with `Permissions.ADMIN_SERVICE`) whenever one or more `SitemapUrlProvider` beans are present in the application context.
- **Configuration Metadata**: Generates `META-INF/spring-configuration-metadata.json` for IDE auto-completion on `gateway.publish.*`.

## Configuration Example

```yaml
gateway:
  publish:
    enabled: true
    routes:
      - id: "myservice-main"
        hosts:
          - "myservice.michibaum.*"
        order: 0
    sitemap:
      static-locations:
        - "/myservice"
    robots:
      crawlers:
        - user-agent: "*"
          allowed:
            - "/myservice"
```

See [Libraries](Libraries.md) for full onboarding instructions and `SitemapUrlProvider` usage examples.
