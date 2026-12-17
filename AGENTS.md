# AGENTS.md

## Project conventions

- **Stack:** Java 17, Spring Boot 3, Gradle (use `./gradlew`), MySQL 8, React, and Vite.
- Run the backend from `pawcare-clinic/backend/`. Run Gradle as `./gradlew bootRun` or `./gradlew test`.
- Run the frontend from `pawcare-clinic/frontend/` and use npm scripts.
- Name every new file, class, variable, method, table, and column in meaningful English.
- Follow layering: `controller -> service -> repository`. Controllers handle HTTP and DTO mapping; services enforce business rules; repositories perform persistence queries.
- Use long values for money in VND and round monetary amounts to the nearest dong.
- Keep REST and UI behavior consistent. Return errors as `{"error":"..."}`:
  - `400` for invalid data.
  - `404` for missing resources.
  - `409` for state or business-rule violations.
- TODAY comes from `PAWCARE_TODAY` in `.env`; the configured value is `2026-12-20`. Never hardcode TODAY into application logic or tests, and never edit `.env` or `PAWCARE_TODAY`.
- Never modify existing `GET /api/stays` or `POST /api/stays` behavior.
- Never edit `database/init.sql`.
- Never commit `.env`, `backend/build/`, `backend/.gradle/`, or `frontend/node_modules/`.
- Preserve existing stay rows and sample data unless a requested operation intentionally updates or inserts a row.
- Use transactions for reschedule and any operation that updates a stay and inserts related history together.

## Validation and HTTP rules

- Use strict `YYYY-MM-DD` parsing for date inputs; reject both malformed strings and non-real calendar dates.
- Validate missing resources before state and business rules unless a task explicitly defines another order.
- For invalid status filters, return `400`; do not allow Spring enum conversion to become a `500`.
- Catch or translate malformed JSON and application exceptions through the existing API error shape.

## Definition of done

For every task:

1. The backend compiles successfully.
2. Success and relevant error cases are verified with `curl`.
3. `npm run build` passes from `pawcare-clinic/frontend/`.
4. Changes are delivered in a small, focused commit.
