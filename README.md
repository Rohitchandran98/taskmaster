# TaskMaster

TaskMaster is the backend for a team task tracker. I built it for the Airtribe "Backend - DB & System Design"
assignment. Users can register, create personal or team tasks, invite teammates, assign tasks, add comments
and attachments, and get live notifications when a task changes.

## Tech stack

- Java 21, Spring Boot 3.5 (Web, Validation, Data JPA, Security)
- PostgreSQL 16 in production, H2 (PostgreSQL mode) for dev and tests
- Flyway for the schema, jjwt for JWT, springdoc for Swagger UI
- JUnit 5, MockMvc, Mockito, embedded PostgreSQL for one compatibility test
- Maven wrapper, Docker Compose, GitHub Actions

## How to run

You need JDK 21 or newer. Maven and a database are not needed for the dev profile.

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

This starts the `dev` profile with an in-memory H2 database (data is lost on restart).
API: `http://localhost:8080/api/v1`, Swagger UI: `http://localhost:8080/swagger-ui.html`.

To run with PostgreSQL in Docker:

```bash
cp .env.example .env          # set JWT_SECRET, e.g. openssl rand -base64 48
docker compose up -d --build
```

Tests: `./mvnw verify`. There is also `scripts/smoke-test.sh` (runs the main flow against a running app)
and `docs/taskmaster.http` (requests for the VS Code REST Client extension).

## Main endpoints

All paths start with `/api/v1`. Everything except register and login needs `Authorization: Bearer <token>`.

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/register`, `POST /auth/login`, `POST /auth/logout` |
| Profile | `GET /users/me`, `PATCH /users/me`, `PUT /users/me/password` |
| Teams | `POST /teams`, `GET /teams`, `GET /teams/{id}`, `GET /teams/{id}/members`, `DELETE /teams/{id}/members/{userId}`, `POST /teams/join` |
| Invitations | `POST /teams/{id}/invitations`, `GET /teams/{id}/invitations`, `GET /invitations`, `POST /invitations/{id}/accept`, `POST /invitations/{id}/decline` |
| Tasks | `POST /tasks`, `GET /tasks`, `GET /tasks/{id}`, `PATCH /tasks/{id}`, `DELETE /tasks/{id}`, `PUT /tasks/{id}/assignee`, `POST /tasks/{id}/complete`, `GET /tasks/assigned-to-me` |
| Comments | `GET/POST /tasks/{id}/comments`, `PATCH/DELETE /tasks/{id}/comments/{commentId}` |
| Attachments | `GET/POST /tasks/{id}/attachments`, `GET /tasks/{id}/attachments/{attId}/download`, `DELETE /tasks/{id}/attachments/{attId}` |
| Notifications | `GET /notifications/stream` (Server-Sent Events) |
| Summary | `GET /tasks/{id}/summary`, `POST /ai/description-draft` |

`GET /tasks` supports `status`, `priority`, `assigneeId`, `creatorId`, `teamId`, `dueFrom`, `dueTo`,
`q` (search in title and description), `sort` (e.g. `dueDate,asc`), `page` and `size`.

Errors come back as `application/problem+json` with a status, a message and a list of field errors for validation.

## Example requests

```bash
API=http://localhost:8080/api/v1

curl -X POST $API/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"Passw0rd!","fullName":"Alice"}'

curl -X POST $API/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"Passw0rd!"}'
# copy accessToken from the response
AUTH="Authorization: Bearer <token>"

curl -X POST $API/teams -H "$AUTH" -H 'Content-Type: application/json' -d '{"name":"Launch squad"}'

curl -X POST $API/tasks -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"title":"Prepare launch checklist","dueDate":"2030-01-15","priority":"HIGH","teamId":1}'

curl "$API/tasks?q=checklist&status=OPEN&sort=dueDate,asc" -H "$AUTH"

curl -N $API/notifications/stream -H "$AUTH"     # live notifications
```

## Design notes

- I used stateless JWTs for login. Since a JWT can't be cancelled, logout saves the token id in a
  `revoked_tokens` table until the token expires, and every request checks that table.
- I kept all the permission checks in the service layer (mainly `TaskService`). Comments, attachments and
  summaries reuse the same "can this user see the task" check.
- If a user can't see a task or team, the API returns 404 instead of 403, so people can't guess ids.
- Filtering is done with JPA Specifications, so each filter is a small piece that gets combined.
  Sort fields are checked against a list of allowed fields.
- Priority is stored as a number so that sorting by priority gives URGENT, HIGH, MEDIUM, LOW.
- Tasks have a `@Version` field, so two people editing the same task at once get a 409.
- Attachments are saved on local disk with a random UUID name, and only the metadata is in the database.
- Notifications use SSE and are only sent after the transaction commits. They are kept in memory, so this
  only works with one instance of the app.
- The summary endpoint uses a `TaskSummaryService` interface. The current implementation is rule-based
  (it builds a few sentences from status, assignee, due date and the latest comment). I made it an interface
  so a different implementation can be plugged in later without touching the controller.
- Flyway owns the schema and Hibernate only validates it. I wrote the migration so it runs on both H2 and
  PostgreSQL, and `PostgresCompatibilityTest` checks it on a real PostgreSQL.

```mermaid
erDiagram
    USERS ||--o{ TEAM_MEMBERSHIPS : "belongs to"
    TEAMS ||--o{ TEAM_MEMBERSHIPS : has
    TEAMS ||--o{ TEAM_INVITATIONS : sends
    TEAMS |o--o{ TASKS : contains
    USERS ||--o{ TASKS : "creates / is assigned"
    TASKS ||--o{ COMMENTS : has
    TASKS ||--o{ ATTACHMENTS : has
```

## Things I'd add next

- Refresh tokens and rate limiting on login
- Sending invitation emails
- Storing attachments in S3 instead of local disk
- PostgreSQL full-text search instead of `LIKE`
- Redis or another broker so notifications work with more than one instance
- An activity log for each task
