# Iteration 3 SQLite persistence

[`schema.sql`](schema.sql) implements the 12 tables from Wassil Ouassel’s Iteration 3 data model (`7f6d1d3`). The [new ER diagram](../artifacts/models/system-data-model.pdf) is generated from this schema. It keeps his table and key names and adds a generated `Referrals.referralType`. The [OCL rules](../artifacts/models/constraints.ocl) use `2ee063a` as their baseline and now require exactly one referral target.

## Run it

Use SQLite 3.37 or newer (`STRICT` tables). From the repository root, initialize and inspect a **new** database:

```sh
sqlite3 -bail clinic.sqlite < database/schema.sql
sqlite3 -bail clinic.sqlite 'PRAGMA foreign_keys = ON; PRAGMA foreign_key_check; PRAGMA integrity_check;'
```

Expect only `ok` from the inspection command: `foreign_key_check` emits no rows if there are no violations, and `integrity_check` emits `ok` for an intact database. `schema.sql` is a one-time initializer, not a migration. Keep generated database files out of version control.

Execute `PRAGMA foreign_keys = ON` **on each connection before starting a transaction**, including reopened and future JDBC connections. For related writes (e.g., insert an appointment, assign resources, update the slot or accept a waiting-list entry), use one transaction. The tested booking flow starts with `BEGIN IMMEDIATE`, commits only after all statements succeed, and rolls back on any failure. Trigger errors abort the failing SQL statement; the caller must roll back its earlier writes.

## OCL mapping

| Original invariant | SQLite enforcement |
| --- | --- |
| `ValidAppointmentTimeRange` | `Appointments.dateTime < endTime`; enforced on insert and update. |
| `ReferralHasReferringProfessional` | `Referrals.referringProfessionalID` is a required, nonempty FK to `HealthcareProfessionals`. An issuer can be external. |
| `ReferralHasRequestedTarget` | Exactly one of `requestedSpecialtyID` (OCL `requestedSpecialty`) and `requestedProfessionalID` must be nonblank and reference an existing row; the other must be `NULL`. Both and neither are rejected on insert and update. |
| `BookedAppointmentWithinProfessionalSchedule` | For `requested`, `confirmed`, and `rescheduled`, appointment and slot insert/update triggers require the specific `slotID`, matching `professionalID`, both endpoints within that slot’s date/time bounds, and a non-`blocked` slot. Both `available` and `booked` satisfy the OCL. The ERD calls the slot date `slotDate`. A slot is a single local day: the DB compares full endpoints against the slot date so an overnight appointment cannot pass just because its end *clock time* fits. `completed` and `cancelled` still require a valid slot FK but do not have the bounds/status requirement. |
| `NoProfessionalDoubleBooking` | Appointment insert/update triggers reject overlap for the same `professionalID`, even across distinct slots. All statuses except `cancelled` count, including `completed`. The SQL applies this rule to every professional ID used in appointments because the ERD FK is to `HealthcareProfessionals` and has no subtype restriction. |
| `NoResourceDoubleBooking` | Triggers reject overlap for the same `resourceID` on `AppointmentResources` insert/update and on changes to appointment times or status. This also catches reactivation of a cancelled booking with an existing allocation. `completed` still counts and `cancelled` does not. |

Intervals can touch at an endpoint without overlapping. Both overlap rules use `a.dateTime < b.endTime AND b.dateTime < a.endTime`.

## ERD representation and open gaps

- SQLite stores diagram `VARCHAR`, `TEXT`, and local date/time fields as `TEXT`; booleans are `INTEGER` (`0` or `1`). Use `YYYY-MM-DD` for dates, `HH:MM:SS` for times, and `YYYY-MM-DDTHH:MM:SS` for timestamps. No offsets, timezone suffixes, or fractional seconds; clients convert to clinic-local time and format explicitly before writing. SQLite `CHECK`s validate the canonical format and calendar values. `Schedules.weekdays` remains a comma-separated `DayOfWeek` set (for example `MONDAY,FRIDAY`, or an empty string for no days); the caller serializes that set and generates actual slots. The schema does not verify that generated slots conform to their recurrence or cross-check their separately recorded schedule and slot owners.
- Nullable FKs are exactly those marked in the ERD: `HealthcareProfessionals.specialtyID`, `AvailabilitySlots.scheduleID`, `Referrals.requestedProfessionalID` / `requestedSpecialtyID`, `WaitingListEntries.targetSpecialtyID` / `offeredSlotID`, and `Appointments.referralID`. A slot with no schedule can be imported directly. Other FKs are required, including `Appointments.slotID`. FKs use immediate `NO ACTION`: SQL cannot delete a referenced parent or change its referenced ID without first handling its dependents. No cascades silently delete or rewrite related records. All three appointment-related professional links (appointment, slot, and schedule) and both referral professional links use the single `HealthcareProfessionals` table, as drawn; no subtype-specific FK is inferred.
- The ERD marks `Patients.insuranceNumber` unique without stating nullability. The schema lets patients without an insurance number use `NULL`, not a fabricated number. SQLite permits multiple `NULL`s under `UNIQUE` but rejects duplicate supplied numbers. The unchanged `coverageType` enum is `RAMQ` or `private`; it has no separate uninsured category. `Appointments.arrivalTime` is nullable so an appointment can exist before check-in. `HealthcareProfessionals.title` can be null for `EXTERNAL`; a `STAFF_ROLE` resource requires `roleType`.
- `ServiceResourceRequirements(serviceID, resourceID)` stores positive `quantityRequired` as drawn. The ERD does not say how a requirement greater than one for a single `resourceID` can be filled. `AppointmentResources(appointmentID, resourceID)` has no quantity and each resource row is one exclusive bookable unit under the original Iteration 3 OCL, including rows with `resourceType = 'STAFF_ROLE'`. This is not the earlier pooled-capacity design. SQL enforces collision prevention, not requirement fulfillment or eligibility by resource status. It also does not infer a slot’s lifecycle status from appointments, automatically process offers, enforce service referral eligibility, or implement workflow/authorization rules.
- `Appointments.notes` is nullable free text for additional notes. There are no separate consultation, clinical record, prescription, payment, or invoice tables in this ERD.

## Referral type and iCalendar lookup

`referralType` is a virtual generated column: `SPECIALTY` when the referral has a `requestedSpecialtyID`, and `PROFESSIONAL` when it has a `requestedProfessionalID`. Do not supply this column in `INSERT` or `UPDATE`. Changing the target in one SQL statement also changes the derived type. The issuer remains mandatory for both types.

[`referral-calendar.sql`](referral-calendar.sql) is the parameterized lookup for the design's referral-type export. It returns only the internal appointment identifier and start/end timestamps; the gateway uses an opaque external UID rather than copying identifiers into an `.ics` file. The lookup does not return patient names, referral reason, or other clinical or insurance data. The application still needs to authorize the caller and generate the file.

This schema initializes a new database. If migrating an older database, first resolve any rows with both targets or neither target with the database owner; the new schema will reject them rather than choose a target silently.

## Java integration boundary

The schema runs independently. The prototype has no Java SQLite driver, adapter, or transaction wiring: the Java demo uses in-memory catalogs and CSV availability import/export. Connecting Java is separate work: add the driver and connection setup, map the existing Java values (or collect required ERD fields the demo does not currently capture), and route reads and atomic writes through the persistence adapter. In-memory consultation records and audit/arrival-actor metadata do not have separate tables or columns in this ERD. Neither the Java SQLite adapter nor the planned iCalendar export is implemented by this directory.
