# Spring Boot Starter Observability

The `spring-boot-starter-observability` module provides shared Micrometer Observation and context propagation auto-configuration across microservices.

## Features

- **`ObservedAspect` Auto-Configuration**: Registers a Micrometer `ObservedAspect` bean when `ObservationRegistry` is present so `@Observed` annotations work out of the box.
- **Automatic `@Service` Method Observation**: Registers `ServiceObservationAspect` to observe public methods on `@Service`-annotated beans (toggleable via `management.observations.services.enabled`, enabled by default).
- **Async Context Propagation**: Provides a `TaskDecorator` bean backed by Micrometer `ContextSnapshot` so trace and observation thread-locals propagate across asynchronous task executors.

## Properties

```yaml
management:
  observations:
    services:
      enabled: true # default: true
```
