# LabFlow Registry

A lab operations portfolio project: register fictional seed samples, import batches, track review decisions, and report the current queue. The demo focuses on what happens when real workflows go wrong: repeated imports, mismatched identifiers, and two reviewers making decisions from the same record version.

**Stack:** Java 21, Spring Boot, Spring Data JPA / Hibernate, MySQL 8.4, Flyway, Bean Validation, Maven. The API uses plain JSON. All sample records are fictional; this is not a clinical system or an affiliate of an employer.

## Run locally

Requires Java 21, Maven, and Docker Compose.

```sh
cp .env.example .env
docker compose up -d --wait mysql
set -a
. ./.env
set +a
mvn spring-boot:run
```

The demo binds to `127.0.0.1` by default. The example passwords are for this isolated demo only. Flyway creates the schema on first startup and Hibernate validates it. Use a fresh database for integration tests; do not point the tests at an existing registry.

## Walk through one workflow

Run from the repository root in a second terminal:

```sh
BASE=http://127.0.0.1:8080

# First call creates two samples; repeating it returns created: 0, unchanged: 2.
curl -fsS "$BASE/api/imports/samples" \
  -H 'Content-Type: application/json' --data-binary @examples/intake.json

# A reviewer starts work using the version they just read.
curl -fsS "$BASE/api/samples/DEMO-1001/transitions" \
  -H 'Content-Type: application/json' \
  -d '{"status":"IN_REVIEW","expectedVersion":0,"reason":"Intake details checked"}'

# Approve the sample at its new version, then inspect history and counts.
curl -fsS "$BASE/api/samples/DEMO-1001/transitions" \
  -H 'Content-Type: application/json' \
  -d '{"status":"APPROVED","expectedVersion":1,"reason":"Review accepted"}'
curl -fsS "$BASE/api/samples/DEMO-1001/events"
curl -fsS "$BASE/api/reports/status"
```

A transition using an old version receives `409` and leaves the history unchanged. Run the demo on a fresh local database to repeat the full walkthrough.

| Endpoint | What it does |
| --- | --- |
| `POST /api/samples` | Register one sample; returns `201` and its location |
| `POST /api/imports/samples` | Import up to 100 normalized sample identifiers; returns new and unchanged counts |
| `GET /api/samples?status=RECEIVED&page=0&size=20` | Filter and page through the queue |
| `GET /api/samples/{code}` | Read current status and version |
| `POST /api/samples/{code}/transitions` | Apply a valid version-checked review step with a reason |
| `GET /api/samples/{code}/events` | Read history in version order |
| `GET /api/reports/status` | Count samples grouped by current status |

## Design decisions

- **Separate data intake from review.** An import can register missing samples, but it cannot move an existing sample to another lot or back to an earlier status. The same sample and lot pair is safe to replay. Duplicate codes within one file are rejected, and a conflicting lot rejects the whole batch. IDs are normalized before checking.
- **Keep current state and history in agreement.** The service writes the current state and corresponding history row in one transaction. A unique sample-code constraint guards concurrent intake; Hibernate's version column guards competing reviews. A history row is unique per sample version, so two requests cannot both record that they made the same version change.
- **Make the review lifecycle explicit.** `RECEIVED → IN_REVIEW → APPROVED or REJECTED`. Terminal states cannot be reopened in this demo. Review reasons and UTC timestamps help an operator understand what happened without reading logs.
- **Prefer explicit migrations and actionable failures.** Flyway owns schema changes. Clients can distinguish invalid input (`400`), unknown samples (`404`) and conflicts (`409`) without exposing SQL errors. Reporting uses an aggregate query rather than fetching all sample rows into Java.

```text
HTTP API → RegistryService (transactions and workflow rules)
         → Spring Data repositories / Hibernate
         → lab_sample + sample_event (MySQL, Flyway-managed)
```

## Verify

```sh
mvn verify
```

By default the HTTP tests run with H2 in MySQL compatibility mode. The GitHub Actions workflow is configured to run those same HTTP tests against MySQL 8.4. To reproduce the MySQL test run locally, create a separate empty test schema and set `LAB_TEST_DB_URL`, `LAB_TEST_DB_USER`, and `LAB_TEST_DB_PASSWORD` before running Maven. The suite covers import replay and rollback, validation, reporting, version history, and concurrent review requests.

See [the code walkthrough](docs/walkthrough.md) for the design trade-offs and a hands-on follow-up exercise.

## Scope and next steps

This is a deliberately small localhost demo, with no user accounts, authorization, clinical records, or regulatory claims. The audit history records changes and reasons, not authenticated reviewer identity. Before any real deployment, add authentication, role-based review permissions, actor identity, a correction workflow, backups, and audit retention requirements. A sensible next iteration would test those workflows with a lab operator before adding new screens.
