---
name: "discord-integration"
description: "Expertise in Discord bot, messaging, and logging integration via spring-boot-starter-discord. Use when configuring Discord notifications, commands, message polling, or rate-limit handling in microservices."
---
# Discord Integration

## When to Use
- Integrating `spring-boot-starter-discord` into a microservice.
- Configuring Discord bot properties, logging appenders, or guild/channel messaging.
- Implementing or modifying Discord commands, message polling, or rate-limit handling.

## Starter Architecture (`spring-boot-starter-discord`)
- **Configuration Properties**: Bound via `DiscordProperties` (`@ConfigurationProperties(prefix = "spring.microservices.discord")`) and `DiscordLoggingProperties`:
  - `enabled` (`Boolean`, default `false`)
  - `botToken` (`String`)
  - `guildId` (`String`)
  - `maxRetries` (`Int`, default `3` for HTTP 429 Too Many Requests handling)
- **Core Components**:
  - `DiscordAutoConfiguration` / `DiscordLoggingAutoConfiguration` (registered via `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`)
  - `DiscordClient` / `DiscordClientImpl` for Discord REST API calls and rate-limit retries (`RateLimitResponseDto`)
  - `DiscordMessageContentBuilder`, `DiscordCommand`, and `DiscordMessagePoller`
  - `DiscordAppender` / `DiscordAppenderDelegator` / `DiscordLogMessage` for forwarding application logs to Discord

## Security & Configuration Rules
- **Never hardcode** `botToken` or `guildId` in `application.yml` or source code; inject via environment variables (see `discord-template.env` and `discord.env`, which is gitignored).
- **Never log** the `botToken` or raw authorization headers.
- Keep `spring.microservices.discord.enabled=false` by default in shared/test configs so local runs and tests do not require live Discord credentials.
- Respect `maxRetries` and Discord's `RateLimitResponseDto` backoff rather than issuing unbounded retries.
