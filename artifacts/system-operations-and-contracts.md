# Appointment Tracking System — system operations and contracts

This is the black-box operation inventory for the [fully dressed use cases](fully-dressed-use-cases.md). It consolidates the baseline contracts, Iteration 2 amendments, [seven SSDs](README.md#system-sequence-diagrams-ssds), and relevant [Iteration 3 OCL constraints](models/constraints.ocl). Contracts specify intended domain effects, not Java method signatures. The last column distinguishes demonstrated prototype behavior from analysis/design. `?` marks an optional argument. The baseline IDs are retained so prior references still resolve; O08 is retired in Iteration 3.

## 1. Operation inventory

An SSD number means the actor invokes the operation in that SSD. Internal checks (including validating a referral, validating a schedule, and allocating resources), system replies, and a phone offer outside the software are **not** additional system operations.

| ID | System operation | SSD / use case | Prototype coverage |
|---|---|---|---|
| O01 | `searchPatient(criteria)` | 1, 2; Search Patient | Subset: one query rather than combined criteria |
| O02 | `searchAvailability(serviceID, professionalID?, locationID?, dateRange, specialtyID?)` | 1, 3, 4 | Subset: professional required, one configured clinic, no resource checks |
| O03 | `requestAppointment(patientID, serviceID, professionalID, locationID, dateTime, referralID?, waitingListEntryID?)` | 1, 5 | Subset: staff clinic/phone request using a slot ID; no resources or waiting-list link |
| O04 | `searchAppointment(patientID, date)` | 2 | Staff-only subset using a simulated session and one clinic |
| O05 | `registerArrival(appointmentID)` | 2 | Simulated staff registers arrival on a confirmed appointment |
| O06 | `viewClinicalRecord(patientID)` | UC09; baseline contract, no SSD | Not demonstrated |
| O07 | `recordConsultation(appointmentID, observations, diagnoses, treatmentRecommendations, followUpRequirements, additionalNotes?)` | 3 | Working-tree prototype demonstrates the core operation without separate appointment notes |
| O08 | Retired: structured prescription tracking | Out of scope in Iteration 3 | — |
| O09 | `requestFollowUp(consultationID, serviceID, professionalID, locationID, dateTime, referralID?)` | 3, UC11 | Not demonstrated |
| O10 | `joinWaitingList(patientID, serviceID, locationID, professionalID?, specialtyID?, dateRange?, referralID?)` | 1, 4; Add Patient to Waiting List. SSD 1 supplies `dateRange`; SSD 4 allows omission. | Not demonstrated |
| O11 | `changeWaitingListPriority(entryID, priorityRank)` | 4 | Not demonstrated |
| O12 | `removeWaitingListEntry(entryID)` | 4, 5 | Not demonstrated |
| O13 | `cancelAppointment(appointmentID)` | 5 | Not demonstrated |
| O14 | `makeAvailability(professionalID, locationID, dateRange, recurrence, startTime, endTime, slotMinutes)` | 6; part of Manage Professional Availability | Subset: one clinic, accepts a `Schedule` and returns generated slots without a schedule ID |
| O15 | `importAvailability(sourcePath)` | 7 | CSV import, with prototype-specific errors and counts of new professionals/slots |
| O16 | `exportAvailability(destinationPath)` | 7 | CSV export; returns `void` and reports completion rather than a count |

The [Iteration 3 use-case diagram](use-cases/use-case-diagram.png) shows additional actor goals not assigned an SSD. The following names/argument lists are analysis interfaces, not SSD amendments or claims of an agreed API. Where the prototype supports only a narrower action, that distinction is shown.

| ID | Operation / proposed interface | Use case and boundary | Prototype coverage |
|---|---|---|---|
| O17 | `confirmAppointment(appointmentID)` | Confirm Appointment; separate from booking and check-in | Staff confirmation using a simulated session |
| O18 | `rescheduleAppointment(appointmentID, professionalID, locationID, dateTime)` | Reschedule Appointment; revalidate replacement interval and resources | Not demonstrated |
| O19 | `registerPatient(patientDetails)` | Manage Patient Registration; create a patient record | Subset: demo patient registration prevents duplicate nonblank insurance numbers |
| O20 | `updatePatientRegistration(patientID, changes)` | Manage Patient Registration; update existing registration | Not demonstrated |
| O21 | `registerProfessional(profile)` | Manage Healthcare Professional Profile; add a professional | Subset: basic demo identity/title/specialty registration |
| O22 | `updateProfessionalProfile(professionalID, changes)` | Manage Healthcare Professional Profile; update an existing profile | Not demonstrated |
| O23 | `viewProfessionalAvailability(professionalID, locationID?, dateRange)` | Manage Professional Availability; review offerings (booked/blocked as well as available), distinct from O02; creation uses O14 | No scoped review operation; demo can list all slot definitions |
| O24 | `manageResource(resourceID?, details)` | Manage Resources; maintain predefined rooms, equipment and assisting roles | Not demonstrated |
| O25 | `issueReferral(patientID, requestedSpecialty?, requestedProfessionalID?, clinicalReason, priority?)` | Issue Referral; actor's referring identity is implicit in the session | Not demonstrated; demo `registerReferral` seeds booking inputs only |
| O26 | `updateReferralStatus(referralID, status)` | Update Referral Status | Not demonstrated |
| O27 | `exportAppointmentsToICal(selector, startDate?, destinationPath)` | Export matching appointments to iCalendar (`.ics`); selection is exactly one professional, patient, or referral type | Integration design; not wired into Java |

The inventory does not imply extra operations for checking availability or resource capacity separately, placing an offer hold, declining/withdrawing an offer, or tracking a phone call. Authorities for broader editing of professional availability are not specified; no edit/delete/block API is asserted. Demo-only setup and state-display functions are documented in the [prototype guide](../prototype/README.md), not treated as additional SSD events.

## 2. Rules shared by the contracts

- **Authorization and data scope.** The authenticated actor is implicit. Check role and scope on each call. Patients act only on their own records. Administrative staff do not receive clinical content. Professionals may access clinical information only within their care scope. Session-based checks in the CLI are simulations, not production authentication.
- **Audit and atomicity.** In the analysis model, retain an `AuditRecord` for each state-changing operation, patient-linked read (e.g., O01, O04, O06), and denied attempt. It links to the acting `SystemUser` and, if identified, the `Patient`. It contains action/outcome metadata only, not search criteria, consultation notes, or medication details. If required audit cannot be retained, return `auditUnavailable` without making the business change or disclosing the result. A rejection leaves business objects unchanged; required denial audit is the exception. An authorized O02 read is not audited. The prototype's added session operations have in-memory audit, not production audit/commit failure semantics.
- **Time, conflicts, and availability.** Use clinic-local time. For a service of positive `durationMinutes`, let `endTime = dateTime + durationMinutes`. Use the half-open interval `[dateTime, endTime)`; touching endpoints do not overlap. A new request starts strictly in the future and fits entirely in one non-blocked `AvailabilitySlot` for the selected professional and location. Recurring schedules materialize slots; imported one-off slots have no originating schedule. A successful appointment links to that slot. A professional cannot have overlapping non-cancelled appointments, even at different locations. Keep the baseline patient conflict check; requested, confirmed and rescheduled appointments occupy patient time. Searches are advisory; booking validates and reserves in one atomic operation, so conflicting simultaneous requests cannot both succeed.
- **Referrals.** A referral has a referring professional and exactly one target: a requested specialty or professional, never both. When `requiresReferral` is true, booking requires one. Any supplied referral must exist, be active, belong to the booked patient, and match its sole target: the selected professional or one of that professional's specialties. Linking a referral to an appointment does not consume it. A missing required referral gives `referralRequired`; an unusable supplied one gives `referralInvalid`.
- **Resources.** Validate required predefined resources at the appointment location over the full service interval. Maintenance resources cannot be assigned to new bookings. Iteration 3 OCL forbids a resource from being assigned to two overlapping non-cancelled appointments; touching endpoints are allowed. The ERD stores `quantityRequired` on `ServiceResourceRequirements` and one association per appointment–resource pair in `AppointmentResources`. It does not define pooled capacity or an allocated quantity on that link.
- **Waiting-list eligibility.** Match service, clinic, all supplied professional/specialty/date preferences, and applicable booking/referral checks. An accepted or removed entry is not eligible; a decline alone neither removes the entry nor excludes it from a later round. A phone offer does not reserve capacity, and the called-entry tracking in an offer round does not require a persisted offer object.

In the contracts below, **Requires** lists the conditions checked for success; **Ensures** states the effects of success. Empty search results are normal successes. For any rejected call the shared atomicity and disclosure rules apply. Failure codes shown on SSDs are retained; common authorization, audit, or commit errors can also apply even where the diagram omits them.

## 3. Contracts

### Patient and availability searches

| Operation | Requires | Ensures / returns | Operation-specific failures |
|---|---|---|---|
| **O01** Search Patient | Authorized lookup; at least one of `insuranceNumber`, `dateOfBirth`, `phoneNumber`, `firstName`, `lastName` | Returns `patientID`, name and birth date for every authorized match of all supplied criteria (partial first/last name allowed), or `[]`. No patient or clinical state changes. The actor, not the system, selects among matches. | `invalidInput`, `accessDenied`, `auditUnavailable` |
| **O02** Search Availability | Known service and known supplied professional/location/specialty; valid date range; if professional and location are supplied, professional practises there | Returns candidate `professionalID`, `dateTime`, `locationID` satisfying all supplied filters and full-duration slot, future start, professional and resource checks; omission widens the corresponding professional/location/specialty filter. Returns `[]` when none. No patient conflict or referral check; creates no reservation or business change. | `invalidInput`, `notFound`, `accessDenied` |
| **O04** Search Appointment | Authorized scheduling-information access; existing patient and valid date. Staff selects the patient through O01 in SSD 2. | Returns appointments for the selected patient on that date at each appointment's clinic, with `appointmentID`, service, professional, location, `dateTime`, status and `arrivalTime`; includes every status or returns `[]`. No clinical data or appointment change; the actor selects one. | `invalidInput`, `notFound`, `accessDenied`, `auditUnavailable` |

### Appointment booking and arrival

**O03 — Request Appointment**

- **Requires:** Actor is staff booking for a registered patient or a patient booking for themselves. Patient, service, professional and clinic exist; the professional practises there. The selected full interval satisfies the time, conflict, referral and resource rules. If `waitingListEntryID` is supplied, the actor is staff; the selected entry exists, belongs to the patient, remains eligible, and matches this service, clinic, professional/specialty/date preferences and applicable referral.
- **Ensures:** Creates one `Appointment` with a unique ID, selected `dateTime` and resulting `endTime`, `status = requested`, `requestedBy = staff` or `patient` as appropriate, and no `arrivalTime`. Links it to the patient, professional, clinic, service, selected `AvailabilitySlot` and supplied referral if any. Associates the required resources with the appointment and reserves them atomically. With `waitingListEntryID`, links the exact entry via *Fills-from* and sets only that entry to `accepted` in the same commit. Does not infer an entry or auto-confirm. Returns `appointmentID`, status, and for waitlist acceptance, `entryID` and `entryStatus`.
- **Rejects if:** `notFound` (including an unknown entry), `invalidInput` (including an ineligible/mismatched entry), `slotUnavailable`, `resourceUnavailable`, `referralRequired`, `referralInvalid`, `accessDenied`, `auditUnavailable`, or `systemError`.

**O05 — Register Arrival**

- **Requires / failure order:** Appointment exists (`notFound`); actor is authorized administrative staff (`accessDenied`); status is `confirmed` (`invalidState`); appointment's clinic-local date is today (`wrongDate`); no arrival was recorded (`alreadyArrived`, with original timestamp); required audit and commit succeed (`auditUnavailable` / `systemError`).
- **Ensures:** Sets `arrivalTime` to the current clinic-local timestamp and associates the appointment with the registering staff member. Returns `appointmentID`, `arrivalTime`, `status = confirmed`. Does not change status, create a consultation, or alter other appointment links.

### Clinical record, consultation and optional outcomes

| Operation | Requires | Ensures / returns | Operation-specific failures |
|---|---|---|---|
| **O06** View Clinical Record | Authorized Healthcare Professional with care scope for an existing patient and clinical record | Returns the record with its consultations and the patient's related referrals only after required audit succeeds. No clinical object changes. | `notFound`, `accessDenied`, `auditUnavailable` |
| **O07** Record Consultation | Authorized assigned professional; confirmed appointment has `arrivalTime` and no previous consultation; patient's `ClinicalRecord` exists; at least one clinical field is nonblank and supplied content is valid | Creates one `Consultation` linked to the appointment and clinical record. Sets the appointment to `completed` and saves any optional `additionalNotes` in `Appointment.notes` together. Returns `consultationID` and `appointmentStatus = completed`. Does not create a separate follow-up. | `accessDenied`, `notFound`, `invalidState`, `invalidInput`, `auditUnavailable`, `systemError` |
| **O09** Request Follow-up | Existing consultation accessible to the acting clinic professional. Derive the patient from the consultation's clinical record; apply O03 booking rules to that patient; no waiting-list entry argument. | Creates a separate appointment and associations as in O03, links it to the originating consultation and sets `requestedBy = staff`. Returns `appointmentID`, `status = requested`. Failure does not undo the consultation or completed appointment. | Same booking failures as O03 apart from waiting-list-entry validation |

### Waiting list and cancellation

| Operation | Requires | Ensures / returns | Operation-specific failures |
|---|---|---|---|
| **O10** Join Waiting List | Registered patient or authorized staff acting for them; existing service/location; at least one valid professional, specialty or date preference; supplied references valid, including a supplied active referral for this patient consistent with stated preferences. At the time of the call no matching opening exists under the service/location/preference filters; an earlier empty search is not conclusive. A referral need not be provided until booking. | Creates one `WaitingListEntry` with a unique ID, request date, supplied criteria, `status = waiting` and initial `priorityRank`. Links it to the appropriate waiting list, patient, service, clinic and any supplied professional/specialty/referral. Returns entry ID, status and priority. No appointment, hold or allocation is created. | `invalidInput`, `notFound`, `availabilityExists`, `accessDenied` |
| **O11** Change Waiting-list Priority | Authorized staff; existing eligible entry; valid new rank | Sets the specified entry's `priorityRank`, returning its ID and rank. No other entry, booking or allocation changes; no tie-breaking rule is implied. | `notFound`, `invalidInput`, `invalidState`, `accessDenied` |
| **O12** Remove Waiting-list Entry | Authorized staff and existing entry eligible for removal | Sets only that entry's status to `removed`; returns `entryID`, `status = removed`. No deletion or change to other entries; no booking or resource change. | `notFound`, `invalidState`, `accessDenied` |
| **O13** Cancel Appointment | Existing appointment, authorized staff or the owning patient, lifecycle permits cancellation (not already cancelled or completed) | Atomically sets `status = cancelled` and releases the professional, patient, and resource reservations for that appointment; cancelled record remains history. Returns ID/status to the cancelling actor and presents authorized staff only with eligible entries (`entryID`, `patientID`, criteria) in highest-priority-first order, possibly `[]`. Does not change entry state or place a hold. Any later acceptance uses O03; a decline is not automatic removal. | `notFound`, `accessDenied`, `invalidState` |

### Availability creation and CSV interchange

| Operation | Requires | Ensures / returns | Operation-specific failures |
|---|---|---|---|
| **O14** Make Availability | Authorized staff; known professional practising at the known clinic; valid inclusive dates, nonempty weekly weekdays or monthly day 1–31, same-day start before end, positive `slotMinutes` dividing the interval exactly; no generated slot overlaps availability for that professional | Records one `Schedule` with the supplied pattern, bounds, daily times and professional/location links. Creates its generated `AvailabilitySlot`s with IDs, clinic, professional, dates/times and initial status `available` in the same commit. Skips absent monthly days; a valid schedule can generate zero slots. Returns `scheduleID` and slot IDs. No booking or resource reservation. | `notFound`, `invalidInput`, `duplicateAvailability` |
| **O15** Import Availability | Authorized staff; readable UTF-8 CSV with exact ordered header `First Name,Last Name,Title,Specialty,Date,Start,End`. Validate all rows, required fields and dates/times (same-day start before end), plus duplicate/overlap checks against existing slots and other rows. | Reuses matching professional identities and commits any new professionals together with new `available` one-off slots linked to their professional and clinic. Returns counts of new slots and professional identities. No appointments, patients, resources, schedules or waiting-list entries are added; existing bookings are not reset. | SSD: `importRejected` with row/error details where applicable. Prototype distinguishes parse errors, `duplicateAvailability`, and I/O errors. |
| **O16** Export Availability | Authorized staff and writable destination | Writes all slot definitions, including past/booked ones, in the O15 format and conceptually returns exported slot count. Does not alter availability or other business state. File does not represent bookings, patient details, resource allocation, or booking state; it is not a backup. | SSD: `exportFailed` on write failure |

### Operations without SSDs

These are compact contracts for the additional inventory entries, not promises of complete design or implementation.

| Operation | Requires | Ensures / returns |
|---|---|---|
| **O17** Confirm Appointment | Authorized staff; known appointment in `requested` state with a valid reservation | Changes only its status to `confirmed`; returns appointment ID/status. Existing time and allocations remain committed; no arrival or consultation is created. Wrong state gives `invalidState`. |
| **O18** Reschedule Appointment | Actor has rescheduling authority; appointment is eligible for rescheduling; replacement professional/location/time passes applicable booking checks for the existing patient/service/referral, excluding the interval being replaced from self-conflict checks | Replaces the booking interval and slot/resource commitments atomically and records the `rescheduled` status. Returns appointment ID and new scheduling details. Failure leaves the old booking and capacity unchanged; follow-on lifecycle rules for `rescheduled` need specification. |
| **O19** Register Patient | Authorized staff; valid, non-duplicate identifying details | Creates a new patient identity and returns its ID. Registration is not booking. The demo accepts name, date of birth, phone, and optional insurance number; this is not a complete registration policy. |
| **O20** Update Patient Registration | Authorized staff; existing patient; valid permitted registration changes | Applies only the permitted registration changes, retaining patient identity and existing appointment/clinical links. |
| **O21** Register Professional / **O22** Update Professional Profile | Authorized staff; valid profile; existing professional for update | Creates the new professional identity or updates the selected profile without invalidating existing links. No availability is created implicitly. |
| **O23** View Professional Availability | Actor authorized to view that professional's offerings; existing professional and valid date/location selection | Returns the availability definitions in scope, not patient or clinical data. Viewing does not change or reserve availability. |
| **O24** Manage Resource | Authorized staff; valid resource details for a predefined room, equipment item or assisting role | Records or updates the resource without invalidating existing commitments or permitting double booking. |
| **O25** Issue Referral | Authorized Healthcare Professional with an identified referring identity and existing patient; exactly one valid requested specialty or professional | Creates one `Referral` with unique ID and issue date, links the patient, issuer and sole target, and derives `referralType` as `SPECIALTY` or `PROFESSIONAL`. Neither both nor neither is valid. Returns the referral ID; no appointment is created. |
| **O26** Update Referral Status | Authorized Healthcare Professional; known referral and allowed status transition | Sets the referral status and returns ID/status. Does not retroactively change appointments linked to the referral; future booking checks the current status. |
| **O27** Export Appointments to iCalendar | Authorized administrative staff; exactly one valid selector (professional, patient, or referral type `SPECIALTY`/`PROFESSIONAL`); valid optional start date and writable destination | Uses the supplied clinic-local start date inclusively, defaulting to today. Exports matching `requested`, `confirmed`, and `rescheduled` bookings, excluding `cancelled` and `completed` records from this design. Emits only allowed scheduling fields; RAMQ numbers, insurance, diagnoses and confidential medical information are excluded from every file. A professional's export also omits patient names. Writes an `.ics` file through the calendar gateway without modifying bookings; a valid search with no matches produces an empty calendar. |

## 4. Open decisions and representation differences

- **Waiting-list and lifecycle policies:** The sources do not specify the initial priority, numerical rank ordering, availability horizon when a waiting-list date preference is omitted, cancellation cutoffs, or full rescheduling and referral status transitions. No implicit removal, expiry, or hold is assumed.
- **CSV clinic and identity:** CSV has no clinic, IDs, or reservation state. The prototype uses one configured clinic and matches professionals by trimmed, case-insensitive first name, last name, title and specialty. A multi-clinic matching/import policy is not specified by the SSD.
- **Availability vs. booking interval:** The prototype only offers a selected slot's start and reserves the whole slot even when the service is shorter. It still stores the actual end and checks full containment. The SSD uses professional/location/start rather than a slot-ID input and does not specify reuse of unused slot minutes or status rules for a partially occupied slot. Whether `endTime` is derived or stored, it must equal the end of the booked service interval.
- **Model coverage:** The relational design does not persist every concept from the domain model. The iCalendar referral selector reads the derived `Referrals.referralType`; `database/referral-calendar.sql` implements the lookup, not file export. Confirm whether exports with an explicit past start date should include `completed` history. The in-memory Java demo enforces the same exclusive-target rule but does not capture the issuing professional required by the database. The SQLite schema enforces the scheduling invariants independently of the Java prototype.
