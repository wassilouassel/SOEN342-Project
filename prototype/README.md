# Appointment tracking — Java CLI proof of concept

Dependency-free, object-oriented **Java 17+**, terminal only. The prototype exercises explicit availability, recurrence, CSV interchange, atomic appointment requests, and the transition from confirmation through arrival to consultation. It is not the complete appointment tracking application. See the [artifact index](../artifacts/README.md) for the design and system-wide requirements.

## Run

From the repository root with JDK 17 or later:

```sh
classes=$(mktemp -d)
javac --release 17 -encoding UTF-8 -d "$classes" prototype/src/clinic/*.java &&
  java -cp "$classes" clinic.Main
rm -rf "$classes"
```

The CLI starts empty and keeps its state in memory. Type `0` to exit. CSV import and export handle availability only, not bookings or patient records. Use synthetic data only.

## Booking walkthrough

1. Choose `1` to register a patient, `2` to create a 30-minute service, and `3` to register a professional. Keep the IDs printed by the CLI.
2. Choose `4` to create two 30-minute slots in a future one-hour window. For weekly recurrence, use the same future date for both bounds and that date’s weekday.
3. Choose `7` to look up the patient and `8` to search openings for the service, professional, and date.
4. Choose `9` and enter the patient, service, and slot IDs, channel (`CLINIC` or `PHONE`), and a referral ID if required. The result is `requested`, not confirmed.
5. Search again to see that the reserved slot is no longer available. Use `10` to inspect the current state.

## Confirm, register arrival, and record a consultation

Follow the booking walkthrough using a slot that starts **later today** in `America/Toronto`. Use today's date for both bounds and today's weekday for a weekly schedule. Search with `8` and book the slot with `9`. Arrival is rejected for other dates.

1. Choose `12` and enter a simulated administrative staff ID (for example, `STAFF1`) and the new appointment ID. The status changes from `requested` to `confirmed`.
2. Choose `13`, enter your simulated staff ID, the patient ID, and today's clinic date. The search returns the appointment; it does not filter by status.
3. Choose `14` with the staff and appointment IDs. Arrival records the current clinic-local time and the staff ID, without changing the status. A second arrival attempt is rejected and leaves the original timestamp intact.
4. Choose `15` with the **assigned** professional's ID (for example, `PRO1`) and the appointment ID. Enter at least one nonblank field, such as a synthetic observation. A consultation ID is returned, and `10` shows the associated appointment as `completed`.

## Make availability without any import

Start a fresh process:

1. Choose `3`; enter `Robin`, `Example`, `Dr.`, `Family Medicine`. Expect `PRO1`.
2. Choose `4`: professional `PRO1`, from `2099-11-02`, to `2099-11-16`, recurrence `WEEKLY`, weekdays `MONDAY,WEDNESDAY`, start `09:00`, end `10:00`, slot duration `30`. The matching weekdays **within inclusive bounds** are expanded into two slots per date. All weekdays, including weekends, are valid choices.
3. For monthly recurrence, choose `4`: professional `PRO1`, from `2099-12-01`, to `2100-03-31`, recurrence `MONTHLY`, day `31`, start `13:00`, end `14:00`, slot duration `30`. December, January and March produce slots; February is **skipped**, not clamped. Start/end bounds remain inclusive.
4. Register a patient and service, then search/book using the printed IDs.

The date window may cover at most 3661 inclusive days. Times must be minute-precision, on one day, with start before end. The window must divide exactly into positive-duration slots; a remainder is rejected rather than silently discarded. Overlapping or duplicate offerings for the same professional are rejected atomically, including conflicts on a later recurrence date. Separate professionals may have simultaneous offerings. An otherwise valid recurrence matching no date creates zero slots and records the schedule; the CLI reports that count. Offering past dates is allowed, but not booking them.

## Referral demonstration (optional)

Register a service with `requires referral = y`. Booking without a referral fails with `referralRequired`. Choose `11`, enter a patient ID, select `SPECIALTY` or `PROFESSIONAL`, enter that one target, and set whether the referral is active. Use the returned referral ID when booking. Any supplied referral must exist, be active, belong to the patient, and match its single target. A successful request does not consume the referral. This demo registration does not capture an issuing professional or replace the full referral issuance workflow.

## Rules and deliberate simplifications

- One configured **Main clinic**; all professionals practise there. `America/Toronto` is the clinic-local time zone. The location and time-zone constants are configuration, not seeded domain data. No location registration or cross-clinic travel rules.
- Booking is performed by a simulated administrative staff operator for a patient at the clinic or by phone. Both channels store `requestedBy=staff`, `status=requested`. There is no automatic confirmation and no patient self-service actor.
- A service specifies duration and whether referral is required. The booked interval is `[slot.start, slot.start + service.durationMinutes)`. The **entire interval** must fit in one offered slot; adjacent slots cannot be combined. Only the slot's start is a candidate; arbitrary start times are not offered.
- A shorter service is allowed within a larger slot, but **reserves the whole selected slot**. The remainder is not split or offered again. Patient conflicts use the actual service interval; professional reservations additionally lock that entire slot. The appointment stores derived `endTime` for clarity in this PoC, unlike the analysis model where duration is derived from the service.
- Requested appointments reserve time. Professional and patient intervals cannot overlap; touching endpoints are allowed. Schedule validation is represented by containment within explicit materialized availability. Imported rows are explicit one-off offerings, not reconstructed recurring schedules.
- Search is **advisory**, filters only professional conflicts, and does not reserve or evaluate patient/referral constraints. Booking repeats time, full-interval, referral, and conflict checks. Every façade operation is `synchronized` on the same `ClinicSystem` instance; check-and-reserve cannot interleave. This is single-process serialization, not a distributed transaction or database lock.
- `Clock` is injectable in `ClinicSystem(Clock)`; time must be strictly later than current clinic-local time. Tests advance a clock after search to demonstrate booking revalidation. Minute-resolution local times are used; DST ambiguity/nonexistent-time policy is not production-grade.
- Patient registration requires name, birth date (not future), and phone. Insurance/RAMQ is optional; only **nonblank** insurance values must be unique. O01 is simplified to one nonblank query: partial combined name, or exact patient ID/phone/insurance. It does not implement the original multi-field criteria API.
- Confirmation, appointment search, arrival and consultation use caller-supplied demo identities, **not real authentication**. Staff can confirm, search and register arrivals. Only the assigned professional can record a consultation, after arrival. A consultation is stored in the patient's record and completes the appointment. Each of these four operations appends audit metadata for success or rejection, without clinical text. This is not a durable audit trail or a general implementation of the system's role and care-scope policies.
- Service/professional compatibility, resource allocation, waitlists, offers, rescheduling, cancellation, clinical-record viewing, prescriptions, follow-up booking, payments and persistence are **not implemented**.

## CSV contract

Exact ordered header:

```csv
First Name,Last Name,Title,Specialty,Date,Start,End
```

UTF-8 input/output preserves accents; an initial UTF-8 BOM and CRLF or LF are accepted. Dates use ISO `YYYY-MM-DD`; times use ISO local time with minute precision (`HH:MM` recommended). All seven values are required; end must follow start on the same date. CSV supports quoted commas/newlines and doubled quotes. Malformed quoting, blank records, missing/extra columns, malformed dates/times, duplicate or overlapping professional availability are rejected with a record number where applicable.

Professionals deduplicate by trimmed, case-insensitive **first name + last name + title + specialty**. Accents are preserved and not stripped. New rows for an existing professional are allowed if they do not overlap. Import parses/validates the whole file, stages all professional/slot changes, then commits together. An exact duplicate is an error (not an idempotent merge). No failed import creates a professional, adds a slot, or resets a booking.

Export contains the **entire availability dataset**, including past and reserved offerings, never just the current search result. It excludes IDs, patients, services, appointments, referrals, and recurrence rules. Reserved status cannot be represented in this specified seven-column format. Output is written to a temporary sibling file, then moved over the target (atomic replacement when the filesystem supports it). The parent directory must exist; an existing target is replaced. Header-only export/import is valid for an empty dataset. Professionals with no slots are not representable in this format.

## Class and system-operation map

`Domain` contains immutable nested records and enums, including `AppointmentStatus`, `Session`, `ClinicalRecord`, `Consultation`, and `AuditEntry`. No mutable collection is exposed. See the [Java class diagram](../artifacts/models/class-diagram.png).

| Class | Responsibility / collaboration |
|---|---|
| `Main` | Interactive UTF-8 terminal adapter; collects complete input before invoking an operation; reports validation errors and handles EOF. |
| `ClinicSystem` | Public synchronized façade; owns the collaborators and injected clock; the single transaction boundary. |
| `PatientCatalog` | Owns patient registration, lookup, search, and snapshots. |
| `AvailabilityCatalog` | Owns professional identity and offered slots; validates/expands schedules and stages imports. |
| `AppointmentBook` | Reserves, looks up, searches and replaces appointments in memory. |
| `ClinicalRecordCatalog` | Creates a record per patient and stores consultations for that record. |
| `AuditLog` | Records metadata for confirmation, appointment search, arrival and consultation, with no clinical text. |
| `CsvAvailabilityStore` | Strict CSV parsing/serialization and filesystem I/O, no business-state mutation. |

| Operation | Actual Java signature and call path |
|---|---|
| Search patient (O01 subset) | `ClinicSystem.searchPatient(String query)` → `PatientCatalog.searchPatient` → matching immutable patients. |
| Search availability (O02 subset) | `searchAvailability(String serviceId, String professionalId, LocalDate from, LocalDate to)` -> catalog slots filtered by duration/future/bounds and `AppointmentBook.professionalAvailable`. |
| Request appointment (O03 subset) | `requestAppointment(String patientId, String serviceId, String slotId, RequestChannel channel, String referralId)` -> catalog `slot`/`professional`, clock/full-fit/referral checks, book conflict checks, `AppointmentBook.reserve`. Professional, location and start derive from selected slot; they are not repeated caller arguments. |
| Make availability | `makeAvailability(Schedule schedule)` -> `AvailabilityCatalog.makeAvailability` -> expand recurrence -> `validateNewSlots` -> commit slots and schedule. |
| Import availability | `importAvailability(Path path)` -> `CsvAvailabilityStore.read` -> `AvailabilityCatalog.importRows` -> staged professional dedupe and slot conflict checks -> commit, return `ImportResult`. |
| Export availability | `exportAvailability(Path path)` → `CsvAvailabilityStore.write` with **all** catalog slots/professionals; returns `void`, CLI reports success. |
| Confirm appointment | `confirmAppointment(Session, String)` → updates a requested appointment in `AppointmentBook`. |
| Search appointments (O04 subset) | `searchAppointment(Session, String, LocalDate)` → delegates patient/date lookup to `AppointmentBook`. |
| Register arrival (O05 subset) | `registerArrival(Session, String)` → records arrival and staff ID on a confirmed appointment for today. |
| Record consultation (O07 subset) | `recordConsultation(Session, String, String, String, String, String)` → appends a `Consultation` to the patient's record and replaces the appointment with its completed version. |

Registration methods are `registerPatient`, `registerService`, `registerProfessional`, and `registerReferral`. Snapshot accessors (`patients`, `services`, `professionals`, `slots`, `schedules`, `appointments`, `referrals`) support the state display and tests. These snapshots are immutable lists of immutable records.

## Verification

Compile with `-Xlint:all` for compiler diagnostics. The test harness is not included in this delivery. The prototype does not implement production authentication, durable audit, persistence, resource allocation, or waiting-list support.
