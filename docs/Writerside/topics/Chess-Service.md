# Chess Service

The Chess Service is a microservice built with Kotlin and Spring Boot that provides functionality for managing chess-related data and operations. It is part of the larger microservices architecture.

## Components

The Chess Service consists of several key components:

### Application Logic (app)

- **Account Management**: Handles user accounts and authentication for chess players.
- **Chess Engine Integration**: Interfaces with chess engines for analysis and move generation.
- **Event Management**: Manages chess events (over-the-board, online, and hybrid), including optional event organizers, optional platforms, time control categories, and chess variants.
- **Event Category Management**: Organizes events into reusable categories.
- **Event Organizer Management**: Manages optional tournament organizers (federations, clubs, companies, or individuals) referenced by events.
- **Game Management**: Handles chess games, including moves, positions, and game states.
- **Opening Management**: Manages chess openings, variations, and move sequences.
- **Person Management**: Handles information about chess players and other individuals.

### APIs (apis)

Contains API interfaces and clients for communicating with other services or external systems.

### Database (database)

Manages the persistence of chess-related data, including entities and repositories for:
- Events (`event`, plus `event_platform_mapping`, `event_time_control_mapping`, `event_variant_mapping`, `event_category_mapping`, and `event_participants`)
- Event Categories (`event_category`)
- Event Organizers (`event_organizer`)
- Games
- Openings
- Players
- Moves

### Security (security)

Handles authentication, authorization, and other security-related functionality specific to the Chess Service. Public discovery endpoints are open for read access, while administrative write endpoints require `CHESS_SERVICE_ADMIN`.

## REST Endpoints

The Chess Service exposes several REST endpoints for interacting with the service, including:

- Endpoints for managing chess openings and moves
- Endpoints for managing chess games
- Endpoints for chess events (`/api/events`):
  - `GET /api/events` (public): Returns all chess events with categories, optional `organizer`, `eventMode` (`OTB`, `ONLINE`, `HYBRID`), `platforms`, `timeControlCategories`, `variants`, and participant IDs.
  - `GET /api/events/recent-upcoming` (public): Returns recent, running, and upcoming events within a 3-month window around the current date.
  - `GET /api/events/search` (public): Searches events by optional `title`, `location`, `dateFrom`, `dateTo`, `eventMode`, `organizerId`, and `platform`.
  - `GET /api/events/{id}` (public, UUID): Returns full event details (`404` if not found).
  - `GET /api/events/{id}/participants` (public, UUID): Returns participants (`Person` with linked accounts) for the event.
  - `GET /api/events/{id}/games` (public, UUID): Returns games played in the event.
  - `POST /api/events` (`CHESS_SERVICE_ADMIN`): Creates a new chess event (`201 Created`). Both `organizerId` and `platforms` are optional so real-life OTB events require neither.
  - `PUT /api/events/{id}` (`CHESS_SERVICE_ADMIN`, UUID): Updates an existing chess event (`404` if not found).
  - `DELETE /api/events/{id}` (`CHESS_SERVICE_ADMIN`, UUID): Deletes a chess event (`204 No Content`, `404` if not found).
- Endpoints for event categories (`/api/event-categories`):
  - `GET /api/event-categories` (public): Returns all event categories ordered alphabetically.
  - `GET /api/event-categories/with-events` (public): Returns all categories together with their associated events.
  - `POST /api/event-categories` (`CHESS_SERVICE_ADMIN`): Creates a new event category (`201 Created`).
  - `PUT /api/event-categories/{id}` (`CHESS_SERVICE_ADMIN`, UUID): Updates an existing event category (`404` if not found).
  - `DELETE /api/event-categories/{id}` (`CHESS_SERVICE_ADMIN`, UUID): Unlinks and deletes an event category (`204 No Content`, `404` if not found).
- Endpoints for event organizers (`/api/event-organizers`):
  - `GET /api/event-organizers` (public): Returns all event organizers ordered alphabetically by name.
  - `GET /api/event-organizers/{id}` (public, UUID): Returns an event organizer by ID (`404` if not found).
  - `POST /api/event-organizers` (`CHESS_SERVICE_ADMIN`): Creates a new event organizer (`201 Created`, `409 Conflict` on duplicate name).
  - `PUT /api/event-organizers/{id}` (`CHESS_SERVICE_ADMIN`, UUID): Updates an existing event organizer (`404` if not found, `409 Conflict` on duplicate name).
  - `DELETE /api/event-organizers/{id}` (`CHESS_SERVICE_ADMIN`, UUID): Deletes an unused event organizer (`204 No Content`, `409 Conflict` if still referenced by events).
- Endpoints for player (`Person`) information:
  - `GET /api/persons` (public): Returns all chess persons with their linked platform accounts.
  - `GET /api/persons/search` (public): Searches persons by optional `firstname`, `lastname`, `federation`, `pageNumber`, and `pageSize` (capped at 50).
  - `GET /api/persons/{id}` (public, UUID): Returns metadata and linked platform accounts for a specific person.
  - `GET /api/persons/{id}/events` (public, UUID): Returns read-only tournament/event summaries in which the person participated, ordered newest-first.
  - `PUT /api/persons` & `PUT /api/persons/{id}` (authenticated): Creates or updates a person record.

## Technologies

- Kotlin
- Spring Boot
- Spring Data JPA
- RESTful APIs
- Docker for containerization
