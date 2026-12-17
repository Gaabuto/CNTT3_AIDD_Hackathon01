# PawCare Implementation Plan

## S1 - Name filter, status 400, and cancel (backend)

1. Add the name contains filter and status filter handling to the existing stay endpoint.
2. Add cancel behavior and API error mapping.
3. Verification: start MySQL and the backend; run `curl` for name-only success, combined name/status success, trimmed and case-insensitive name input, invalid status `400`, successful cancel `200`, missing cancel `404`, and cancel of `CANCELLED` or `COMPLETED` `409`.

## S2 - Reschedule and history table (backend)

1. Create a new English-named reschedule history table/entity/repository.
2. Implement reschedule state, date, capacity, fee, and transaction rules.
3. Verification: run `curl` success/error cases for 0% fee, 15% fee, 30% fee, 2-reschedule limit, full SMALL date, invalid date, past pickup date, missing stay, completed/cancelled stay, and history reload after the reschedule.

## S3 - Complete and daily report (backend)

1. Implement completion, loyalty discount, final amount, and completed date.
2. Implement the daily capacity and revenue report endpoint.
3. Verification: run `curl` for `PAW10` success, the 100000 dong cap, no loyalty code, unknown code, `PAW10` on 1 night, future pickup, missing stay, completed/cancelled state, completed-date aggregation, missing report date, and invalid report date.

## S4 - React UI for 4.1

1. Add a name input and wire it with the existing status filter.
2. Add Cancel buttons to eligible stay rows and refresh the displayed list after success.
3. Verification: run the frontend, enter a trimmed/case-insensitive name, combine it with status, submit invalid status only through API if exposed, cancel success/cancelled/missing/error cases, and confirm `npm run build`.

## S5 - React UI for 4.2

1. Add a Reschedule action and date input.
2. Add a history view that loads and displays persisted history for a stay.
3. Verification: run `npm run build`, then use the UI and API to verify fee outcomes and error banners for limit, full date, invalid date, past pickup, and missing/completed/cancelled states.

## S6 - React UI for 4.3

1. Add a Complete action with an optional loyalty code field.
2. Add a daily report view with a date input and capacity/revenue output.
3. Verification: run `npm run build`, then verify successful completion, loyalty discount, missing/invalid code, future pickup, missing stay/state errors, and daily report missing/invalid date cases.

## S7 - Final regression

1. Stop the backend, reload `database/init.sql`, and start the backend again.
2. Verification: create a stay through `curl`, verify status filtering still works, and run targeted success/error checks for S1-S3.
3. Verification: run `npm run build` in `pawcare-clinic/frontend/`.
4. Verification: run `git status --short` and confirm no `.env`, build output, Gradle cache, or frontend dependencies are staged or modified; make only a small commit for the implementation scope.
