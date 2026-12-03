# Appointment Tracking System — SOEN 342

Iteration 3 submission. This Java 17 terminal application manages patient and professional registrations, referrals, availability, appointments, resources, and the waiting list for one clinic. Staff check patients in and export appointments to iCalendar. The assigned professional closes a consultation with free-text notes and can request a follow-up. SQLite retains committed records between runs.

## Run

From the repository root on macOS or Linux, with a **JDK 17 or newer**, Bash, `curl`, and either `sha256sum` or `shasum`:

```sh
./scripts/run.sh --db ./clinic.sqlite
```

The [launcher](scripts/run.sh) builds [the Java source](src/clinic/) and downloads a checksum-pinned SQLite JDBC driver from Maven Central on first use. No database server, `sqlite3` command, or Maven installation is needed. The CLI creates the database on first use and reopens it at the same path; do not initialize it manually. Use a separate database for each demonstration. At the main prompt, `99` lists commands and `0` exits. Completed commands save immediately.

**Use synthetic data only.** Actors are simulated, not authenticated, and the local database is not encrypted. The clinic operates in `America/Toronto`. Payments, structured prescriptions, and integrations with RAMQ, pharmacies, or online calendars are out of scope. The `.ics` file can be imported into a calendar application.

## CLI walkthrough

Start with an unused database path. The fixed clock makes it Monday, April 1, 2030 at 08:00 in Toronto; omit `--clock` for real time.

```sh
./scripts/run.sh --db ./walkthrough.sqlite --clock 2030-04-01T12:00:00Z
```

Enter the menu number, then one value per prompt in the order shown. **Blank** means press Enter without typing. The IDs below assume a new database. For the export, use an unused `.ics` path if the example path already exists.

| Menu | Enter at the prompts | Expected result |
|---|---|---|
| `1` Register patient | `Ari`, `Example`, `1990-01-01`, `555-0100`, **blank**, `private` | Patient `P1` |
| `2` Register service | `Consultation`, `30`, `n` | Service `M1` |
| `3` Register professional | `Robin`, `Example`, `Dr`, `Family`, `DEMO-1`, `family_physician` | Professional `PRO1` |
| `4` Make availability | `PRO1`, `2030-04-01`, `2030-04-01`, `WEEKLY`, `MONDAY`, `09:00`, `10:00`, `30` | Slots `S1` and `S2` |
| `7` Search patient | `STAFF1`, `Ari`, **blank**, **blank**, **blank**, **blank** | Staff sees `P1`, name, and birth date; the search is audited under `STAFF1` |
| `8` Search openings | `M1`, `PRO1`, **blank**, `2030-04-01`, `2030-04-01` | Both slots are available; searching reserves nothing |
| `9` Request appointment | `STAFF1`, `P1`, `M1`, `S1`, `CLINIC`, **blank**, **blank** | Appointment `A1` is requested |
| `12` Confirm appointment | `STAFF1`, `A1` | `A1` is confirmed |
| `18` Export iCalendar | `STAFF1`, `PROFESSIONAL`, `PRO1`, **blank**, `/tmp/clinic-demo.ics` | One event at 09:00 Toronto time, with no patient name |
| `14` Register arrival | `STAFF1`, `A1` | `A1` is checked in, not completed |
| `15` Close consultation | `PRO1`, `A1`, `Demo observation`, **blank**, **blank**, **blank**, `Synthetic additional note` | Consultation `C1` and appointment completion are saved together |
| `0` Exit; restart; `16` View clinical record | Relaunch with the same `--db` and `--clock`, then enter `16`, `PRO1`, `P1` | The assigned professional can read the saved consultation and note |

Menus `7` and `9` require a nonblank simulated administrative staff ID before looking up records. The entered ID identifies the actor in the audit log; it is not authenticated. Menu `32` still uses the patient's own ID.

Re-exporting after completion yields no event for `A1`. Menu `18` takes exactly one filter: `PROFESSIONAL` plus a professional ID, `PATIENT` plus a patient ID, or `REFERRAL_TYPE` plus `SPECIALTY` or `PROFESSIONAL`. It exports requested, confirmed, and rescheduled appointments on or after the given clinic date (today if blank), with event times in UTC. Only patient-specific exports can include the patient's name; exports never include clinical notes or insurance details. An export can replace an existing regular file after its preparation audit commits.

Use `17` with `PRO1`, `C1`, `M1`, `S2`, **blank** to request a follow-up. Use `5`/`6` for availability CSV import/export: the header is `First Name,Last Name,Title,Specialty,Date,Start,End`, and the file contains slot definitions, not a database backup. Import rejects ambiguous professional matches and assigns synthetic IDs, not verified licenses, to new profiles. Use `24`/`25` to configure resources and service requirements, `26`–`31` for staff waiting-list and appointment changes, and `32`–`34` for simulated patient self-service. Staff cancellation (`29`) reports the released slot ID and eligible entries in priority order. Use that slot ID and an entry ID with `30` to record an offer and then its acceptance or decline. `OFFER` checks eligibility and capacity but does not reserve anything. `ACCEPT` revalidates the booking and, on success, creates the appointment and its required allocations. `DECLINE` records the outcome without booking or removing the entry. Menu `35` registers an external referring professional. Menu `11` accepts an optional positive referral priority, which is shown only in the authorized clinical record and does not change waiting-list rank. Type `99` at the main prompt to list every command.

## Submission artifacts

| Artifact | Files |
|---|---|
| Use-case diagram | [PNG](artifacts/use-cases/use-case-diagram.png) |
| Use cases (UC1–UC24) | [Use cases](artifacts/fully-dressed-use-cases.md) |
| System operations and operation contracts | [Contracts](artifacts/system-operations-and-contracts.md) |
| Domain model | [PNG](artifacts/models/domain-model.png) |
| OCL constraints | [OCL](artifacts/models/constraints.ocl) |
| Design class diagram | [PNG](artifacts/models/class-diagram.png) |

The domain model, use cases, SSDs, and contracts describe the system without implementation details. The class diagram and interaction diagrams show the Java design in [`src/clinic`](src/clinic/): [`ClinicSystem`](src/clinic/ClinicSystem.java) is the controller that receives every system operation and delegates to the catalogs and the appointment book.

### System sequence diagrams

One per use case.

| Use case | SSD |
|---|---|
| UC1: Request Appointment | [PNG](artifacts/ssd/01-request-appointment.png) |
| UC2: Register Patient Arrival | [PNG](artifacts/ssd/02-register-patient-arrival.png) |
| UC3: Record Consultation | [PNG](artifacts/ssd/03-record-consultation.png) |
| UC4: Add Patient to Waiting List | [PNG](artifacts/ssd/04-add-patient-to-waiting-list.png) |
| UC5: Manage Waiting List | [PNG](artifacts/ssd/05-manage-waiting-list.png) |
| UC6: Cancel Appointment | [PNG](artifacts/ssd/06-cancel-appointment.png) |
| UC7: Offer Available Appointment | [PNG](artifacts/ssd/07-offer-available-appointment.png) |
| UC8: Make Availability | [PNG](artifacts/ssd/08-make-availability.png) |
| UC9: Import Availability | [PNG](artifacts/ssd/09-import-availability.png) |
| UC10: Export Availability | [PNG](artifacts/ssd/10-export-availability.png) |
| UC11: Search Patient | [PNG](artifacts/ssd/11-search-patient.png) |
| UC12: Issue Referral | [PNG](artifacts/ssd/12-issue-referral.png) |
| UC13: Manage Professional Availability | [PNG](artifacts/ssd/13-manage-professional-availability.png) |
| UC14: Export Appointments to iCalendar | [PNG](artifacts/ssd/14-export-appointments-to-icalendar.png) |
| UC15: Search Availability | [PNG](artifacts/ssd/15-search-availability.png) |
| UC16: Confirm Appointment | [PNG](artifacts/ssd/16-confirm-appointment.png) |
| UC17: Reschedule Appointment | [PNG](artifacts/ssd/17-reschedule-appointment.png) |
| UC18: Manage Patient Registration | [PNG](artifacts/ssd/18-manage-patient-registration.png) |
| UC19: Manage Healthcare Professional Profile | [PNG](artifacts/ssd/19-manage-healthcare-professional-profile.png) |
| UC20: Manage Resources | [PNG](artifacts/ssd/20-manage-resources.png) |
| UC21: View Patient Clinical Record | [PNG](artifacts/ssd/21-view-patient-clinical-record.png) |
| UC22: Update Referral Status | [PNG](artifacts/ssd/22-update-referral-status.png) |
| UC23: Register Medical Service | [PNG](artifacts/ssd/23-register-medical-service.png) |
| UC24: Request Follow-up Appointment | [PNG](artifacts/ssd/24-request-follow-up-appointment.png) |

### Interaction diagrams

Each diagram realizes one system operation, starting from the message received by the controller.

| System operation | Interaction diagram |
|---|---|
| `cancelAppointment` | [PNG](artifacts/interactions/cancel-appointment.png) |
| `changeWaitingListPriority` | [PNG](artifacts/interactions/change-waiting-list-priority.png) |
| `contactWaitingList` | [PNG](artifacts/interactions/contact-waiting-list.png) |
| `exportAppointmentsToICal` | [PNG](artifacts/interactions/export-appointments-to-ical.png) |
| `exportAvailability` | [PNG](artifacts/interactions/export-availability.png) |
| `importAvailability` | [PNG](artifacts/interactions/import-availability.png) |
| `joinWaitingList` | [PNG](artifacts/interactions/join-waiting-list.png) |
| `makeAvailability` | [PNG](artifacts/interactions/make-availability.png) |
| `recordConsultation` | [PNG](artifacts/interactions/record-consultation.png) |
| `registerArrival` | [PNG](artifacts/interactions/register-arrival.png) |
| `removeWaitingListEntry` | [PNG](artifacts/interactions/remove-waiting-list-entry.png) |
| `requestAppointment` | [PNG](artifacts/interactions/request-appointment.png) |
| `requestFollowUp` | [PNG](artifacts/interactions/request-follow-up.png) |
| `searchAppointment` | [PNG](artifacts/interactions/search-appointment.png) |
| `searchAvailability` | [PNG](artifacts/interactions/search-availability.png) |
| `searchPatient` | [PNG](artifacts/interactions/search-patient.png) |

### Persistence

The [SQLite schema](database/schema.sql) preserves the original scheduling tables. The application applies [additive SQL](database/extensions/) for consultations, arrivals, waiting-list offers, referral priorities, and calendar UIDs. A [diagram of the persisted tables and keys](database/system-data-model.png) accompanies the schema; it is a database reference, not one of the UML design models.

### Rendering the diagrams

The PlantUML sources live in `.plantuml/` (not tracked). `.plantuml/render.sh` renders them into `artifacts/`; it needs Java and Graphviz.

## Team

| Name | Student ID |
|---|---|
| armin mohebbipou | 40243251 |
| wassil ouassel | 40320013 |
| Mostafa Maraie | 40261020 |
