# PawCare Feature Specification

## Scope and data conventions

- TODAY is loaded from `PAWCARE_TODAY` in `.env` and must not be hardcoded or changed.
- Kennel types are `SMALL` and `LARGE`.
- SMALL pricing is 200000 VND per night.
- LARGE pricing is 250000 VND per night.
- Capacity is 4 `BOOKED` stays per pickup date per kennel type. SMALL and LARGE counts are separate.
- Money is represented as `long` VND and rounded to the nearest dong.
- API errors use `{"error":"..."}` with `400` for invalid input, `404` for missing stays, and `409` for invalid state or rule violations.

## 4.1 Filter by name, status filter, and cancel

### Filter by name

- `GET /api/stays` may accept an optional name filter and an optional status filter.
- Trim the name filter at both ends.
- Match names with a contains, case-insensitive search.
- Combine name and status filters with AND.
- Treat SQL wildcard characters `%` and `_` literally: searching for `a%b` or `a_b` must not match by wildcard behavior.
- An empty or whitespace-only name filter means no name filtering.
- If status is invalid, return `400`. Valid statuses are `BOOKED`, `CANCELLED`, and `COMPLETED`.

The existing GET behavior and POST create behavior must remain unchanged except for the explicitly added name filter and the corrected invalid-status response.

### Cancel

- Missing stay: `404`.
- A stay whose status is `CANCELLED` or `COMPLETED`: `409`.
- Only `BOOKED` stays may be cancelled.
- Cancellation keeps the stay row and updates only `status=CANCELLED`.
- Return the updated stay with HTTP `200`.

## 4.2 Reschedule

### Validation and state order

Apply checks in this order:

1. Missing stay: `404`.
2. State/rule checks for the stay: only `BOOKED` is reschedulable; otherwise `409`.
3. Input data: `newDate` must match `YYYY-MM-DD`, be a real calendar date, differ from the current pickup date, and not be before TODAY; violations use `400`.
4. Rule violations: pickup date is already in the past, more than 2 reschedules, or the destination date and kennel type already have 4 `BOOKED` stays; use `409`.

This order also defines precedence when several errors apply. For example, a missing stay remains `404`, even if another field is invalid.

### Reschedule rules

- Only `BOOKED` stays may be rescheduled.
- `newDate` must be `YYYY-MM-DD`, a real date, and different from the current pickup date.
- `newDate` cannot be before TODAY.
- A maximum of 2 reschedules is allowed. The third reschedule attempt returns `409`.
- The destination date may hold at most 4 `BOOKED` stays for the same kennel type.
- If the current pickup date is before TODAY, rescheduling is `409`.
- Notice days is `pickupDateOld - TODAY`, expressed in calendar days.
  - Notice days at least 3: fee is 0.
  - Notice days 1 or 2: fee is 15% of `totalPrice`, rounded to the nearest dong.
  - Notice days 0: fee is 30% of `totalPrice`, rounded to the nearest dong.
  - Notice days less than 0: `409`.
- Success updates the pickup date, increments `reschedule_count` by 1, and adds the fee to `total_fee`.
- Success inserts one reschedule history row containing the old date, new date, notice days, fee, and created date.
- The stay update and history insert must execute in one database transaction.
- Success response is `{ "stay": ..., "fee": ..., "history": [...] }`.
- History persists after reload.

Use a new English-named history table and meaningful English column names. The history belongs to a stay and must include a stay identifier.

## 4.3 Complete and daily report

### Complete

- Missing stay: `404`.
- Any status other than `BOOKED`, including `CANCELLED` and `COMPLETED`, returns `409`.
- If pickup date is after TODAY, return `409`.
- `loyaltyCode` is optional. Missing or blank means no discount.
- `PAW10` is valid only for stays with at least 2 nights:
  - Discount is 10% of `totalPrice`, rounded to the nearest dong.
  - Discount is capped at 100000 VND.
- Another loyalty code, or `PAW10` for a 1-night stay, returns `400`.
- `finalAmount = totalPrice + totalFee - discount`.
- Success saves discount, final amount, `status=COMPLETED`, and `completed_date=TODAY`.
- The completed date is today, not the pickup date.
- Once completed, reschedule and cancel both return `409`.

### Daily report

- Report date `D` must be provided and must be a valid real `YYYY-MM-DD` date; missing or invalid date returns `400`.
- Capacity for `D` contains:
  - `SMALL`: count of `BOOKED` stays with pickup date `D`, and remaining slots `4 - count`.
  - `LARGE`: count of `BOOKED` stays with pickup date `D`, and remaining slots `4 - count`.
- Counts and remaining slots are separate for the two kennel types.
- Revenue for `D` contains only stays completed on `completed_date=D`:
  - Count.
  - Sum of `totalPrice`.
  - Sum of `totalFee`.
  - Sum of `discount`.
  - Sum of `finalAmount`.
- Use 0 for absent sums.

## Required edge cases

- **Order 14:** Rex is already past pickup: pickup date `2026-12-16` versus TODAY `2026-12-20`; reschedule or completion rules must apply based on their respective endpoints.
- **Order 3:** pickup date equals TODAY. A valid reschedule has a 30% fee of `totalPrice`.
- **SMALL 2026-12-26:** already has 4 `BOOKED` stays (orders 6, 7, 8, and 9). Rescheduling a SMALL stay to this date returns `409`.
- **Order 10:** already rescheduled 2 times and must return `409` on another reschedule attempt.
- **Order 16:** rescheduled once, so it is eligible for only one more reschedule.
- **Validation order:** missing stay `404`, state violation `409`, invalid data `400`, business-rule violation `409`, as defined above.
- **Name search wildcards:** `%` and `_` are literal characters, not SQL wildcard operators.

## Out of scope

- Authentication and authorization.
- Pagination.
- Deleting stays.
- Editing fields other than fields explicitly changed by filter, cancel, reschedule, or complete operations.
- Changing TODAY.
- Changing `database/init.sql`.
- Refactoring existing unrelated application code.
