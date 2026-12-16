# BudgetFlix API

Backend API for BudgetFlix. It serves movie metadata, accepts media upload jobs, integrates with the RabbitMQ-based video processing worker, tracks processing progress in Redis, determines streamability, and broadcasts progress updates over WebSocket.

The API does not process videos or serve HLS files directly. Video processing belongs to the worker; generated HLS files are served by Nginx.

## Tech Stack

| Area | Technology |
| --- | --- |
| Language | Java 17 |
| Framework | Spring Boot 3.4.12 |
| API | Spring Web REST |
| Persistence | Spring Data JPA, Hibernate, PostgreSQL |
| Migrations | Flyway |
| Messaging | RabbitMQ |
| Temporary state | Redis |
| Realtime updates | WebSocket |
| Mapping | MapStruct |
| Boilerplate | Lombok |
| Build | Maven Wrapper |
| Container | Docker |
| CI/CD | GitHub Actions, GHCR |

## Project Structure

```text
src/main/java/hu/budgetflix/api
|-- client       # External API clients (TMDB)
|-- config       # Application, RabbitMQ, WebSocket and progress config
|-- consumer     # RabbitMQ consumers
|-- controller   # REST endpoints
|-- exception    # Exception handling
|-- mapper       # Entity to DTO mapping
|-- model        # Entities, DTOs, enums
|-- producer     # RabbitMQ producer
|-- repository   # Spring Data repositories
|-- service      # Business logic
`-- websocket    # Progress WebSocket handler
```

## Endpoints

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/movies` | List movies |
| `GET` | `/api/metadata/client?query=...` | Search metadata via TMDB |
| `PUT` | `/api/upload` | Create an upload job and publish it to the worker |
| `GET` | `/api/job` | List jobs with `id`, `movieId`, `status`, `errorMsg`, `progressWebSocketUrl` |
| `POST` | `/api/job/{id}/retry` | Retry a failed job |
| `GET` | `/api/stream/{id}` | Get the HLS stream path when streamable or `DONE` |

Example job response:

```json
[
  {
    "id": "550e8400-e29b-41d4-a716-446655440000",
    "movieId": 1,
    "status": "PROCESS",
    "errorMsg": "",
    "progressWebSocketUrl": "ws://localhost/ws/progress/550e8400-e29b-41d4-a716-446655440000"
  }
]
```

Example upload request:

```json
{
  "jobID": "550e8400-e29b-41d4-a716-446655440000",
  "title": "Example Movie",
  "type": "MOVIE",
  "videos": {
    "1080": "/uploads/example-1080.mp4"
  },
  "overview": "Example overview"
}
```

Stream response:

```json
{
  "path": "/stream/movies/1/hls/index.m3u8"
}
```

## Processing Flow

1. `PUT /api/upload` creates a movie and job with `PROCESS` status.
2. The API publishes the job to RabbitMQ queue `video.upload`.
3. The worker processes the video and sends progress messages to `video.progress`:
   - Job ID in AMQP `correlation_id`
   - Body: `{"c": <completedSegments>}`
4. The API stores temporary progress in Redis with a 20-minute TTL and marks the movie streamable after 20 completed segments.
5. The API broadcasts changed progress states only to clients connected to that job's WebSocket URL.
6. The worker sends final `DONE` or `ERROR` statuses through `video.upload.retry`. `DONE` persists `streamable = true` and removes the job; `ERROR` stores the error message.

## WebSocket Progress Events

Each job response contains a ready-to-use `progressWebSocketUrl`:

```text
ws://<host>/ws/progress/{jobId}
```

The frontend does not filter events or build the endpoint manually:

```javascript
const job = jobs[0];
const socket = new WebSocket(job.progressWebSocketUrl);

socket.onmessage = (event) => {
  const message = JSON.parse(event.data);

  if (message.type === "error") {
    console.error(message.message);
    return;
  }

  // message contains progress and streamability for this job
};
```

No client-to-server connection or subscription JSON is required. Invalid job IDs are rejected during the handshake. If the job does not exist, the API sends an error message and closes the socket with close code `4404`.

Progress event:

```json
{
  "type": "progress",
  "jobId": "550e8400-e29b-41d4-a716-446655440000",
  "movieId": 1,
  "completedSegments": 12,
  "percentage": 60,
  "streamable": false
}
```

Error event:

```json
{
  "type": "error",
  "jobId": "550e8400-e29b-41d4-a716-446655440000",
  "message": "Job not found"
}
```

## Configuration

Environment variables used by the API:

| Area | Variables |
| --- | --- |
| PostgreSQL | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` |
| RabbitMQ | `SPRING_RABBITMQ_HOST`, `SPRING_RABBITMQ_PORT`, `SPRING_RABBITMQ_USERNAME`, `SPRING_RABBITMQ_PASSWORD` |
| Queue names | `QUEUES_UPLOAD`, `QUEUES_UPLOAD_RETRY`, `QUEUES_PROGRESS` |
| Redis connection | `SPRING_DATA_REDIS_HOST`, `SPRING_DATA_REDIS_PORT`, `SPRING_DATA_REDIS_PASSWORD` |
| Progress behavior | `MEDIA_PROGRESS_STREAMABLE_SEGMENTS`, `MEDIA_PROGRESS_REDIS_TTL` |
| Progress WebSocket | `PROGRESS_WEBSOCKET_BASE_URL` |
| Metadata | `TMDB_ACCESS_TOKEN` |

RabbitMQ queue definitions, Redis server configuration, and infrastructure wiring belong to the infra project.

## Running

Tests do not require external services:

```bash
./mvnw test
```

On Windows:

```powershell
.\mvnw.cmd test
```

Build the application:

```bash
./mvnw clean package -DskipTests
```

Run the full stack through the infrastructure Compose configuration. The API is available behind Nginx on port `80`; the `dev` profile uses `spring.jpa.hibernate.ddl-auto=update` and the `prod` profile validates the schema and relies on Flyway migrations.
