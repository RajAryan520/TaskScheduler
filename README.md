# Distributed Task Scheduler

A distributed task scheduler built with **Java 21**, **Spring Boot**, **PostgreSQL**, **Apache Kafka**, and **Docker Compose**.

## Architecture

- **PostgreSQL (Source of Truth)**: Stores job definitions/state (`jobs`) and persistent per-attempt history (`job_executions`), managed via Flyway.
- **`scheduler-service` (2 instances: `scheduler-1`, `scheduler-2`)**:
  - Exposes the REST API (`/api/v1/jobs`) for creating, listing, pausing, resuming, cancelling, and inspecting jobs.
  - Runs a `@Scheduled` DB poller using an atomic `UPDATE ... WHERE id IN (SELECT ... FOR UPDATE SKIP LOCKED) RETURNING *` query to guarantee **zero duplicate dispatch** across scheduler instances.
  - Publishes `JobDispatchEvent` messages to Kafka (`task-dispatch-events`, 4 partitions), with compensating DB rollback if Kafka publishing fails.
- **`worker-service` (2 instances: `worker-1`, `worker-2`)**:
  - Consumes `task-dispatch-events` as part of consumer group `task-worker-group` (`concurrency: 2`).
  - Offloads execution to a bounded `ThreadPoolTaskExecutor` (`core=4, max=8, queue=50`) with `Semaphore` backpressure.
  - Uses a pluggable Strategy + Registry pattern (`TaskHandler` / `TaskHandlerRegistry`) supporting `LOG_TASK`, `HTTP_WEBHOOK`, and `SIMULATED_FAIL`.
  - Implements **DB-backed exponential backoff retries** (`RETRY_WAIT` with `2s`, `4s`, `8s` delays re-polled by `scheduler-service`) and Dead Letter Queue (`task-dlq-events`) on exhausted retries.

---

## Quick Start (Docker Compose)

```bash
docker compose up --build
```

Services started:
- **PostgreSQL 16**: `localhost:5432`
- **Apache Kafka (KRaft)**: `kafka:9092` (internal) / `localhost:9092` (host)
- **Scheduler 1 & 2**: `http://localhost:8080` and `http://localhost:8082`
- **Worker 1 & 2**: `http://localhost:8081` and `http://localhost:8083`

---

## Demo Commands (`curl`)

### 1. Create a `ONE_TIME` Job (`LOG_TASK`)
```bash
curl -X POST http://localhost:8080/api/v1/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "daily-cleanup-log",
    "taskType": "LOG_TASK",
    "jobType": "ONE_TIME",
    "payload": "{\"message\":\"Hello from Distributed TaskScheduler\",\"sleepMs\":1000}"
  }'
```

### 2. Create a `CRON` Job (runs every 15 seconds)
```bash
curl -X POST http://localhost:8080/api/v1/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "every-15s-heartbeat",
    "taskType": "LOG_TASK",
    "jobType": "CRON",
    "cronExpression": "*/15 * * * * *",
    "payload": "{\"message\":\"Cron tick executed\"}"
  }'
```

### 3. Demo Exponential Backoff Recovery (`SIMULATED_FAIL`)
Fails attempts 1 & 2, then succeeds on attempt 3:
```bash
curl -X POST http://localhost:8080/api/v1/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "flaky-job-recovery",
    "taskType": "SIMULATED_FAIL",
    "jobType": "ONE_TIME",
    "maxRetries": 3,
    "payload": "{\"failAttempts\":2}"
  }'
```

### 4. Inspect Job & Execution History
```bash
curl http://localhost:8080/api/v1/jobs
curl http://localhost:8080/api/v1/jobs/<JOB_ID>/executions
```

### 5. Pause, Resume, and Cancel
```bash
curl -X POST http://localhost:8080/api/v1/jobs/<JOB_ID>/pause
curl -X POST http://localhost:8080/api/v1/jobs/<JOB_ID>/resume
curl -X DELETE http://localhost:8080/api/v1/jobs/<JOB_ID>
```
