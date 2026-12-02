# Appointment Tracking System — fully dressed use cases

These are black-box narratives: they describe what actors and the system do, not the messages or implementation inside the system. Cases 1–7 cover the seven existing SSDs. Cases 8–10 cover additional critical goals marked in the [Iteration 3 use-case diagram](use-cases/use-case-diagram.png). Case 11 covers the new iCalendar export. See the [operation inventory and contracts](system-operations-and-contracts.md) for guard conditions and the [CLI walkthrough](../README.md#cli-walkthrough) for the implemented interface.

**Scope:** Appointment Tracking System, Iteration 3. Billing, payments, structured prescriptions, and transfer to RAMQ or pharmacies are out of scope. All cases are user-goal level except Search Patient (an included subfunction). Actors are signed in and act within their authorized scope. A patient sees only their own information; staff receive scheduling and identity information, not clinical content. For an operation that requires audit, failure to retain the audit record prevents the business change or disclosure. The minimum guarantees below apply per operation: later failures do not undo a prior successful operation.

| Case | Goal | Trace |
|---|---|---|
| 1 | Request Appointment (UC03) | [SSD 1](ssd/01-request-appointment.png) |
| 2 | Register Arrival (UC07) | [SSD 2](ssd/02-register-arrival.png) |
| 3 | Conduct Consultation and Record Clinical Information (UC08; Close / Finalize Appointment in Iteration 3) | [SSD 3](ssd/03-record-consultation.png) |
| 4 | Add Patient to Waiting List / Manage Waiting List | [SSD 4](ssd/04-manage-waiting-list.png) |
| 5 | Cancel Appointment and Offer Available Appointment | [SSD 5](ssd/05-cancel-and-offer.png) |
| 6 | Make Availability | [SSD 6](ssd/06-make-availability.png) |
| 7 | Import / Export Availability CSV | [SSD 7](ssd/07-import-export-availability.png) |
| 8 | Search Patient | Included goal in SSDs 1–2; independently dressed here |
| 9 | Issue Referral | Iteration 3 diagram and referral invariants; no SSD |
| 10 | Manage Professional Availability | Iteration 3 diagram; creation is covered by SSD 6, not a separate SSD for the broader goal |
| 11 | Export Appointments to iCalendar | [Export interaction](interactions/04-export-appointments-to-ical.png) |

## 1. Request Appointment (UC03)

- **Primary actor:** Administrative Staff; alternate primary actor: Patient using their own record.
- **Stakeholders and interests:** Patient wants a suitable appointment; staff and the clinic want a valid request without professional, patient, or resource conflicts; the professional needs enough time for the service.
- **Trigger:** A patient asks for an appointment at the clinic, by phone, or through the analysis model's self-service path.
- **Preconditions:** The actor may request appointments; the intended patient is registered. No availability result or referral is presumed.
- **Minimum guarantee:** A rejected request creates no appointment or allocation, uses no capacity, leaves any referral/waiting-list entry unchanged, and reveals no unauthorized information.
- **Success guarantee:** One appointment is `requested` (not confirmed), with the selected availability and all required resources allocated for the service interval. Any supplied valid referral is linked but not consumed.

**Main success scenario**

1. The actor searches for the patient using identifying criteria (case 8).
2. The system shows matching patients; the actor selects the intended patient.
3. The actor requests openings for a service and date range, optionally narrowing by professional, location, or specialty. The system presents candidate times and locations with their professionals; this does not hold any capacity.
4. The actor chooses a candidate and requests it, supplying a referral when required. An ordinary request does not identify a waiting-list entry.
5. The system rechecks that the requested full service interval is in future, fits the selected availability, has no applicable scheduling conflicts, and can be allocated all required resources. It checks any required or supplied referral.
6. The system commits the appointment and required allocations together and returns the appointment identifier with status `requested`.

**Extensions / alternatives**

- **2a — No patient found:** The actor revises the search criteria or stops. Registration is a separate case, not an implicit part of booking.
- **3a — No availability:** The actor changes the filters or stops. If the patient wants to wait, the actor explicitly requests a waiting-list place with location and preferences (case 4); no appointment is created.
- **5a — Slot taken, ineligible, or overlapping:** The system rejects the request (`slotUnavailable`). The actor may search again and, if no match remains, choose the waiting-list path.
- **5b — Required resource unavailable:** The system rejects the request (`resourceUnavailable`) without reserving any of the other resources.
- **5c — Referral missing or invalid:** The system reports `referralRequired` or `referralInvalid`; the actor may retry with a usable referral.
- **1–6a — Input, identity, authorization, audit, or commit failure:** No rejected call changes booking state. The system reports the failure without disclosing protected data.

## 2. Register Arrival (UC07)

- **Primary actor:** Administrative Staff.
- **Stakeholders and interests:** The patient wants their arrival recorded once; the professional needs a reliable arrival timestamp; the clinic needs a trace of who registered it.
- **Trigger:** A patient arrives for an appointment and asks staff to check them in.
- **Preconditions:** Staff may look up appointments and register arrivals. The target appointment must already be confirmed before arrival can be recorded; confirmation is separate from this use case.
- **Minimum guarantee:** No rejected attempt overwrites an arrival timestamp, changes status, or creates a consultation.
- **Success guarantee:** The selected appointment has a clinic-local arrival timestamp and a link to the staff member who recorded it; its status remains `confirmed`.

**Main success scenario**

1. Staff searches for the patient (case 8) and selects the intended record from the results.
2. Staff requests the patient's appointments for the applicable date; the system displays scheduling details, status, and any arrival timestamp.
3. Staff selects the appointment and requests that the patient's arrival be recorded.
4. The system checks that the appointment exists, staff has permission, the appointment is confirmed, its date is today at the clinic, and no arrival is already recorded.
5. The system records the timestamp and staff link, and returns the appointment identifier, arrival time, and unchanged status.

**Extensions / alternatives**

- **1a — No patient found:** Staff retries with corrected criteria or stops.
- **2a — No appointment found:** Staff verifies the patient and date or stops; there is no appointment to check in.
- **4a — Appointment missing or staff not allowed:** The system rejects the request (`notFound` or `accessDenied`).
- **4b — Not confirmed:** The system rejects it (`invalidState`); check-in does not confirm the appointment.
- **4c — Not today at the clinic:** The system rejects it (`wrongDate`).
- **4d — Already arrived:** The system reports `alreadyArrived` with the original arrival timestamp, not a new one.
- **5a — Audit or commit failure:** No arrival change is saved; staff may retry after the failure is resolved.

## 3. Conduct Consultation and Record Clinical Information (UC08)

- **Primary actor:** The assigned Healthcare Professional.
- **Stakeholders and interests:** The patient wants their record protected and accurate; the professional wants to save the encounter and arrange further care if needed; the clinic wants a single consultation per appointment.
- **Trigger:** After seeing the patient, the professional submits the consultation information to close the appointment.
- **Preconditions:** The professional is assigned to the appointment and has care scope; the patient has a clinical record; the appointment was confirmed and arrival was recorded.
- **Minimum guarantee:** A failed recording creates no consultation and does not complete the appointment. Failure to book a later follow-up does not undo a recorded consultation.
- **Success guarantee:** The consultation is linked to the appointment and clinical record, and the appointment is `completed`. Additional details may be kept as free-text appointment notes. Follow-up is a separate request.

**Main success scenario**

1. The professional selects the appointment and submits consultation information: observations, diagnoses, treatment recommendations, and/or follow-up requirements. At least one clinical field is nonblank. The professional may include free-text additional notes when closing the appointment.
2. The system validates assignment and care scope, the appointment and arrival, the patient's clinical record, and the submitted notes. It verifies there is no consultation already linked to the appointment.
3. The system records the consultation and completes the appointment together, returning the consultation identifier and the completed status. If provided, it saves additional notes with the appointment.

**Extensions / alternatives**

- **2a — Missing record, access denied, unconfirmed/unarrived appointment, prior consultation, or invalid notes:** The system rejects recording and leaves the appointment and clinical record unchanged except for required audit metadata.
- **3a — Audit or commit failure:** The consultation and the completion are both discarded.
- **3b — Follow-up required (UC11):** The professional searches for suitable openings and requests one using the consultation identifier. The system derives the patient from that consultation, rechecks scheduling, referral and resource rules, and records a separate `requested` appointment if valid. If no opening is found, or booking fails, no follow-up is created; the professional may search again, or the patient/staff may separately use case 4.

## 4. Add Patient to Waiting List / Manage Waiting List

- **Primary actor:** Patient or Administrative Staff for entry creation; Administrative Staff for priority changes and removal.
- **Stakeholders and interests:** The patient wants their preferences recorded; staff need to maintain priorities and remove individual entries without accidentally removing other requests.
- **Trigger:** No matching appointment is available and the patient explicitly requests a place, or staff initiates maintenance of an existing entry.
- **Preconditions:** In the join flow the patient is registered and identified; a self-service requester acts only for themselves. In the maintenance flows staff is authorized to manage the selected entry.
- **Minimum guarantee:** A rejection leaves the entry and its priority unchanged, creates no partial entry, and neither books nor holds an appointment.
- **Success guarantee:** One entry is `waiting` with the recorded service, clinic, preferences and initial priority; in a maintenance flow, only the selected eligible entry's priority or removal status changes.

**Main success scenario**

1. The requester identifies the patient (case 8 if needed; SSD 4 starts with the patient already identified).
2. The requester searches availability for the service and relevant filters. The system reports no availability.
3. The requester asks to join the waiting list for the service and clinic, supplying at least one professional, specialty, or date preference and optionally a referral.
4. The system validates identity, permissions, and criteria, and rechecks for availability rather than treating the earlier search as definitive.
5. The system records the entry as `waiting` and returns its identifier, status, and initial priority. It holds no capacity.

**Extensions / alternatives**

- **2a / 4a — Availability is found:** At step 2 the requester may use case 1; if a matching opening appears by step 4, the system rejects the join (`availabilityExists`). It does not book automatically.
- **4b — Missing patient, invalid preferences or referral, or denied access:** No entry is created. The requester may correct the data or stop.
- **5a — Change priority (also a separate staff trigger):** Staff selects the exact eligible entry and supplies a new priority. The system validates and stores the new rank and returns it. Equal priorities do not imply a fixed tie-breaker.
- **5b — Remove entry (also a separate staff trigger):** Staff selects an eligible entry and requests removal. The system marks it `removed` and reports the result. A declined phone offer does not itself perform this step.
- **5c — Maintenance rejection or audit/commit failure:** No priority or status change is applied to the relevant entry; a previously committed join remains valid.

## 5. Cancel Appointment and Offer Available Appointment

- **Primary actor:** Patient cancelling their own appointment or Administrative Staff. Staff is the primary actor for the offer extension; a waitlisted patient participates by phone outside the system.
- **Stakeholders and interests:** The cancelling patient wants an unambiguous cancellation; staff and the clinic want released capacity to be reusable; waitlisted patients want offers in priority order and no automatic removal on decline.
- **Trigger:** The patient or staff requests cancellation of a selected appointment.
- **Preconditions:** The actor has permission; the appointment exists in a state eligible for cancellation. Staff must be authorized to see waiting-list candidates and to book for them.
- **Minimum guarantee:** If cancellation fails, the appointment and allocations remain as before. If subsequent acceptance booking fails, the cancellation stands, no new appointment or allocation is created, and the selected waiting-list entry is unchanged.
- **Success guarantee:** The appointment is `cancelled` and no longer consumes capacity. Staff receive a priority-ordered candidate list (possibly empty). If a new booking succeeds, only its exact waiting-list entry is marked `accepted`, and the new appointment is `requested`.

**Main success scenario**

1. The cancelling actor selects the appointment and asks to cancel it.
2. The system validates the appointment, permissions and cancellable state. It marks the appointment cancelled and frees professional time and allocated resource capacity together.
3. The system returns cancellation confirmation to the actor. It presents only to authorized staff the eligible waiting-list entries, whose preferences and booking constraints match the released opening, in highest-priority-first order.
4. Staff chooses the highest-priority eligible entry not yet contacted in this round and offers the appointment by phone. The patient accepts.
5. Staff requests the opening for that patient and supplies that exact entry identifier and any applicable referral.
6. The system revalidates the booking and entry. It records the appointment and allocations and links and marks that entry `accepted` in one change. The system returns the new appointment and entry status; staff stops the round.

**Extensions / alternatives**

- **2a — Not found, denied, invalid state, or audit/commit failure:** Cancellation is rejected; no capacity is freed and the offer round does not start.
- **3a — No eligible entries, or staff does not continue:** Cancellation is complete without a replacement booking.
- **4a — Equal priority:** Staff may choose among entries at the same highest eligible priority.
- **4b — Patient declines:** Staff may explicitly remove the entry (case 4); otherwise it remains eligible for future rounds and is not contacted again in this round. Staff may continue with the next eligible entry, subject to availability.
- **6a — Slot lost, required resource unavailable, invalid referral/entry, or other booking failure:** No new booking or entry change is committed. If the opening is no longer available, staff stops; otherwise staff may continue with the next eligible entry. The phone offer itself never holds the slot or resources.

## 6. Make Availability

- **Primary actor:** Administrative Staff.
- **Stakeholders and interests:** Staff and the professional want accurate recurring offerings; patients need dependable availability; the clinic wants overlapping definitions rejected.
- **Trigger:** Staff needs to publish a professional's recurring availability at a clinic location.
- **Preconditions:** Staff may create offerings for the selected professional and clinic; the professional practises there.
- **Minimum guarantee:** A rejected request creates no schedule or slots and leaves existing availability and appointments unchanged.
- **Success guarantee:** One schedule and all generated slots are recorded together; none reserves an appointment or clinic resource.

**Main success scenario**

1. Staff chooses the professional and clinic location, an inclusive date range, a weekly set of weekdays or monthly day of month, the daily start and end, and a slot length in minutes.
2. The system validates the inputs and expands the pattern into whole slots, skipping months without the requested day. It checks all generated intervals against existing offerings for that professional.
3. The system saves the schedule and its slots together and reports the schedule identifier and generated slot identifiers.

**Extensions / alternatives**

- **2a — Missing profile/location, invalid date range or recurrence, or invalid times/length:** The system rejects the request. The daily interval must have start before end and be exactly divisible by a positive slot length.
- **2b — Overlapping availability:** The system rejects the complete request (`duplicateAvailability`), even if only one generated interval conflicts.
- **2c — Pattern has no occurrence in range:** The system may successfully record the valid schedule with zero generated slots.
- **3a — Authorization, audit, or commit fails:** The system saves neither schedule nor slots.

## 7. Import / Export Availability CSV

- **Primary actor:** Administrative Staff.
- **Stakeholders and interests:** Staff want to exchange availability definitions in a known format; the clinic wants all-or-nothing import without disturbing bookings; patients need their booking and clinical data excluded from interchange.
- **Trigger:** Staff receives an availability file to load or needs a full availability extract for another system.
- **Preconditions:** Staff is authorized for the requested file operation and can supply the appropriate path. Export can run as soon as the application opens; no prior import is required.
- **Minimum guarantee:** A failed import leaves professionals, slots, and appointments as before. Export does not change them, even if writing fails; a successful import is not undone by a later export failure.
- **Success guarantee:** Import creates only new professional identities as needed and valid one-off availability slots; export writes all slot definitions, including past or booked ones, in the same format, without patient or booking data.

**Main success scenario**

1. Staff chooses import and provides the source path.
2. The system reads UTF-8 CSV with the ordered fields `First Name,Last Name,Title,Specialty,Date,Start,End`. It validates the full file, resolves professional identities, and checks new intervals for duplicates or overlaps.
3. The system records the new professionals and slots together and reports their counts. It leaves existing bookings intact.
4. Staff chooses export and provides a destination path. The system writes the complete availability dataset, not just currently bookable slots, and reports success and the conceptual exported slot count.

**Extensions / alternatives**

- **1a — Export only / 3a — Import only:** Staff may begin directly at step 4 or stop after step 3. The actions are independently invoked.
- **2a — Unreadable file, invalid header or record, or overlapping intervals:** The system rejects the entire import and reports the reason with a record reference where applicable. Staff can correct and retry.
- **3b — Authorization, audit, or commit fails:** The system does not add any professional or slot.
- **4a — Destination cannot be written:** The system reports export failure; neither the domain data nor an earlier successful import is changed.

## 8. Search Patient

- **Primary actor:** Administrative Staff; Patient for their own record; an authorized Healthcare Professional when lookup is part of access to a patient's clinical record.
- **Stakeholders and interests:** Staff/clinician need the intended identity; patients need protection from disclosure and erroneous selection.
- **Trigger:** The requester needs to identify a registered patient to continue another task.
- **Preconditions:** The actor is authorized to look up patients within their scope.
- **Minimum guarantee:** Lookup changes no patient, appointment, referral or clinical facts and discloses no data outside the actor's scope.
- **Success guarantee:** The actor gets only identifying fields for authorized matches and explicitly selects the intended patient when continuing. No appointment or clinical record is opened automatically.

**Main success scenario**

1. The actor supplies at least one supported criterion: insurance number, birth date, phone number, first name, or last name.
2. The system finds patients in scope that match all supplied criteria. Name criteria allow partial matches.
3. After retaining required audit metadata, the system displays patient identifier, name, and birth date for each match, without clinical content.
4. The actor selects the patient to use in the calling workflow.

**Extensions / alternatives**

- **2a — No match:** The system returns an empty result; the actor revises the criteria or stops.
- **2b — Invalid criteria or denied access:** The system rejects the lookup without revealing protected information.
- **3a — Several matches:** The system does not select a patient for the actor; the actor chooses or refines the criteria.
- **3b — Audit unavailable:** The system returns no patient information.

## 9. Issue Referral

- **Status:** Analysis derived from the Iteration 3 use-case diagram, referral model, and [constraints](models/constraints.ocl). CLI command 11 issues a referral; 23 updates its status.
- **Primary actor:** Authorized Healthcare Professional.
- **Stakeholders and interests:** The patient needs a usable referral for appropriate care; the referring professional needs the record attributed to them; booking staff need to validate the target without seeing the clinical reason.
- **Trigger:** The referring professional determines that the patient should be referred to a specialty or a clinic professional. The local CLI also supports a registered external issuer, without granting access to the clinic's records.
- **Preconditions:** The patient and referring professional are identified; the actor has authority to issue the referral for that patient.
- **Minimum guarantee:** A rejection creates no referral and changes no booking or existing referral; no clinical detail is exposed to staff.
- **Success guarantee:** A referral identifies the patient, the referring professional, and exactly one requested specialty or professional. Issuance itself creates no appointment.

**Main success scenario**

1. The professional selects the patient and enters exactly one requested target (specialty or professional) with the referral details.
2. The system checks the actor's authority, the referring professional's identity, and the selected target. It derives the referral type from that choice.
3. The system records the referral under that professional and patient and returns its identifier. The referral may later be supplied to booking; booking still checks whether it is active and applicable.

**Extensions / alternatives**

- **2a — Neither target, both targets, or an invalid reference:** The system rejects the request. The professional corrects the information or stops.
- **2b — Referring identity absent or actor unauthorized:** The system does not issue a referral.
- **3a — Audit or commit fails:** The system does not save a referral or disclose it as issued.

## 10. Manage Professional Availability

- **Status:** Iteration 3 marks this broader goal as critical. This narrative covers reviewing offerings and the known creation path. Detailed professional privileges and whether an actor may edit, block, or delete existing slots are not specified. CLI command 22 reviews published offerings without changing them.
- **Primary actors:** Administrative Staff and Healthcare Professional, within their permitted scope. The existing Make Availability SSD specifically assigns creation to staff.
- **Stakeholders and interests:** Staff and professionals need an accurate view of offerings, separate from patient details; the clinic cannot invalidate existing non-cancelled appointments through availability changes.
- **Trigger:** Staff or a professional needs to review availability for a professional and date range, or staff needs to publish new offerings.
- **Preconditions:** The professional is known and the actor may manage or view the relevant availability. The scope of an actor's access is checked before showing any results.
- **Minimum guarantee:** An unauthorized or rejected request makes no schedule or slot change and exposes no patient or clinical data. Existing appointment-to-slot links remain valid.
- **Success guarantee:** The authorized actor sees the availability definitions in scope; if staff requests creation and it succeeds, the schedule and new slots are committed as in case 6. Merely inspecting the definitions neither books nor holds capacity.

**Main success scenario**

1. The actor selects the professional and date range, optionally narrowing by location.
2. The system verifies access and shows availability definitions in scope, distinct from an advisory search for bookable service times.
3. Staff identifies missing offerings and supplies a recurrence pattern and slot details (case 6).
4. The system validates and records the new schedule and slots as in case 6, leaving existing bookings intact.

**Extensions / alternatives**

- **2a — No offerings:** The system returns an empty set. Staff may proceed to step 3; otherwise the actor stops.
- **2b — Review only:** The actor needs no changes, or is a professional without established creation rights under SSD 6. The case ends after review.
- **2c — Invalid selection or denied access:** The system returns no protected data and changes nothing.
- **4a — Conflicting or invalid additions, audit or commit fails:** The system rejects the creation as in case 6. Review does not grant authority to modify existing slot definitions.

## 11. Export Appointments to iCalendar

- **Primary actor:** Administrative Staff.
- **Stakeholders and interests:** Patients and professionals want appointments in an external calendar without transferring confidential records; staff need an export they can verify and share with the intended recipient.
- **Trigger:** Staff requests an `.ics` file for a professional, patient, or referral type.
- **Preconditions:** Staff is authorized to export the selected appointments and has selected exactly one criterion and an output destination.
- **Minimum guarantee:** No clinical notes, diagnoses, insurance details, or RAMQ numbers are included. Professional and referral-type exports also omit patient names. An unsuccessful export does not modify any appointment.
- **Success guarantee:** The `.ics` file contains only matching requested, confirmed, and rescheduled appointments starting on or after the requested clinic-local date, or today if no date was supplied. Completed and cancelled appointments are excluded.

**Main success scenario**

1. Staff selects a professional, patient, or referral type (`SPECIALTY` or `PROFESSIONAL`), an optional start date, and the destination.
2. The system validates the selection and retrieves matching active bookings for the date range.
3. The system prepares events using only permitted scheduling fields. After the preparation audit commits, it writes the `.ics` file by atomic replacement.
4. The system reports the export result. Importing the file into an external calendar is outside the system.

**Extensions / alternatives**

- **2a — Invalid selection, date, or authorization:** Reject the export. Do not disclose appointment data.
- **2b — No matching appointments:** The system writes a valid calendar with no events and reports zero matching appointments.
- **3a — File write fails:** Report the failure rather than reporting an export as completed.
