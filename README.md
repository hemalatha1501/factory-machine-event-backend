# Factory Machine Event Backend System

## Overview

This project implements a backend system for ingesting and analyzing machine events in a factory environment.  
Machines continuously send events describing production activity and defects.  
The system is responsible for:

- Receiving and storing machine events
- Deduplicating and updating events correctly
- Validating incoming data
- Providing statistical insights over a time window
- Remaining thread-safe under concurrent ingestion

The implementation is done using **Spring Boot**, **Spring Data JPA**, and **Hibernate**, with an in-memory database (H2) used for testing.

---

## Architecture
The application follows a layered Spring Boot architecture:

Controller Layer\
├─ EventController\
│   ├─ POST /events/batch\
│   └─ GET  /events/stats\
│\
Service Layer\
├─ EventIngestionService\
│   ├─ Validation (duration, future eventTime)\
│   ├─ Deduplication & update logic\
│   └─ Concurrency-safe ingestion\
│\
├─ StatsService\
│   ├─ Time-window filtering (eventTime based)\
│   ├─ Defect aggregation\
│   └─ Health status evaluation\
│\
Domain Model\
├─ Event\
│   ├─ eventId (Primary Key)\
│   ├─ machineId\
│   ├─ eventTime\
│   ├─ receivedTime\
│   ├─ durationMs\
│   └─ defectCount\
│\
├─ StatsResult (DTO)\
│   ├─ machineId\
│   ├─ start\
│   ├─ end\
│   ├─ eventsCount\
│   ├─ defectsCount\
│   ├─ avgDefectRate\
│   └─ status\
│\
Repository Layer\
└─ EventRepository (Spring Data JPA)\
│\
Database\
└─ Relational DB (H2 for tests / any SQL DB)

Responsibilities
- Controller: HTTP request handling and parameter binding
- Service: Business logic (validation, deduplication, updates, statistics)
- Repository: Persistence and querying using JPA
- Database: Durable storage and concurrency safety


---

## Event Format

Each machine event is represented as JSON:

```json
{
  "eventId": "E-123",
  "eventTime": "2026-01-15T10:12:03.123Z",
  "receivedTime": "2026-01-15T10:12:04.500Z",
  "machineId": "M-001",
  "durationMs": 4312,
  "defectCount": 0
}
```
---
## Dedupe & Update Logic

Each incoming event is uniquely identified by its `eventId`.  
The system applies deterministic rules to decide whether an event should be **accepted**, **deduplicated**, **updated**, or **ignored**.

### Comparison Strategy

Two events with the same `eventId` are considered **identical** if all of the following fields match:

- `machineId`
- `eventTime` (compared at epoch-millisecond precision)
- `durationMs`
- `defectCount`

> `receivedTime` is **not** part of payload equality.  
> It is only used to decide which event version wins.

---

### Decision Rules

| Scenario | Outcome |
|--------|---------|
| New `eventId` | Accepted and stored |
| Same `eventId` + identical payload | Deduplicated (ignored) |
| Same `eventId` + different payload + newer `receivedTime` | Existing record updated |
| Same `eventId` + different payload + older or equal `receivedTime` | Ignored |

---

### Winning Record Rule

When two events with the same `eventId` have different payloads:

- The event with the **strictly newer `receivedTime`** wins
- Older or equal `receivedTime` events are ignored
- Updates replace **all mutable fields** of the existing record

This guarantees:
- Deterministic conflict resolution
- Idempotent ingestion
- Correct behavior under concurrent ingestion

---

### Why This Works

- Prevents duplicate records
- Handles out-of-order event delivery
- Ensures the latest known state is always stored
- Safe under concurrent writes due to database primary key + transactional logic

---

## Validation Rules

All incoming events are validated **before** any deduplication or update logic is applied.

An event is **rejected** if any of the following conditions are met:

- ❌ `durationMs < 0`
- ❌ `durationMs > 6 hours` (21,600,000 milliseconds)
- ❌ `eventTime` is **more than 15 minutes in the future** compared to server time

Rejected events:
- Are **not stored**
- Are included in the ingestion response under `rejections`
- Contain the corresponding rejection reason (e.g., `INVALID_DURATION`, `EVENT_TIME_IN_FUTURE`)

---

## Special Defect Rule

The field `defectCount` has a special semantic meaning:

- `defectCount = -1` means **“unknown defects”**

Such events:
- ✅ Are **stored** like any other valid event
- ❌ Are **ignored in defect-related calculations**
    - Not included in `defectsCount`
    - Not counted toward `avgDefectRate`

This allows the system to:
- Preserve event history even when defect data is unavailable
- Prevent skewing health metrics due to missing information

---
## API Endpoints
### 1. Ingest Events (Batch)

#### POST /events/batch

##### Request Body
``` json
[
{
"eventId": "E-1",
"eventTime": "...",
"receivedTime": "...",
"machineId": "M-001",
"durationMs": 1000,
"defectCount": 0
}
]
```
##### Response
``` json
{
  "accepted": 950,
  "updated": 10,
  "deduped": 30,
  "rejected": 10,
  "rejections": [
    {
      "eventId": "E-99",
      "reason": "INVALID_DURATION"
    }
  ]
}
```
### 2. Query Stats

#### GET /events/stats?machineId=M-001&start=...&end=...

##### Rules

- start is inclusive

- end is exclusive

Query window uses eventTime, not receivedTime

##### Response
``` json
{
  "machineId": "M-001",
  "start": "2026-01-15T00:00:00Z",
  "end": "2026-01-15T06:00:00Z",
  "eventsCount": 1200,
  "defectsCount": 6,
  "avgDefectRate": 2.1,
  "status": "Warning"
}
```
##### Health Status

- Healthy → avg defect rate < 2.0

- Warning → avg defect rate ≥ 2.0

---
## Thread Safety

The system is thread-safe due to:

- Database-level primary key constraint on eventId

- Transactional service layer (@Transactional)

- Deterministic update rules using receivedTime

- No shared mutable in-memory state

Concurrency is verified using multi-threaded ingestion tests.

---

## Data Model
Table: events

| Column        | Type         |
| ------------- | ------------ |
| event_id      | VARCHAR (PK) |
| machine_id    | VARCHAR      |
| event_time    | TIMESTAMP    |
| received_time | TIMESTAMP    |
| duration_ms   | BIGINT       |
| defect_count  | INT          |

---
## Performance Strategy

- Batch ingestion uses simple linear iteration

- O(1) lookups via primary key index

- Minimal object creation

- No blocking synchronization

- Database-backed deduplication

- A batch of 1,000 events is processed comfortably under 1 second on a standard laptop.
---

## Tests Implemented

The following mandatory test cases are fully covered:

- Identical duplicate event → deduped

- Different payload + newer receivedTime → updated

- Different payload + older/equal receivedTime → ignored

- Invalid duration rejected

- Future eventTime rejected

- defectCount = -1 ignored in defect totals

- Start/end boundary correctness (inclusive/exclusive)

- Thread-safety under concurrent ingestion
---
## Setup & Run Instructions
### Prerequisites

- Java 17+

- Maven 3+

### Run Tests
``` bash
mvn clean test
```
### Run Application
``` bash
mvn spring-boot:run
```
---
## Assumptions & Trade-offs

- receivedTime is trusted as provided by the service

- Stats are calculated on persisted events only

- Top defect lines endpoint is not implemented (out of scope)

- H2 is used for testing, but any SQL DB can be used in production

---
## Future Improvements

The following improvements can be made in the project:

- Top defect lines endpoint

- Pagination for stats queries

- Indexing optimizations for large datasets

- Async ingestion pipeline (Kafka / queue-based)

- API rate limiting & authentication
---
## Conclusion

This project provides a robust, thread-safe, and well-tested backend system that adheres closely to the assignment requirements and clean backend design principles.