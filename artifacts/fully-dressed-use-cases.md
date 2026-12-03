# Appointment Tracking System — Use Cases

This document gives the text of every use case shown in the [use case diagram](use-cases/use-case-diagram.png). The critical use cases (UC1 to UC14) are written in the fully dressed format. The non-critical use cases (UC15 to UC24) are written in the brief format.

| Use case | Name | Primary actor | Format |
|---|---|---|---|
| UC1 | Request Appointment | Administrative Staff | Fully dressed |
| UC2 | Register Patient Arrival | Administrative Staff | Fully dressed |
| UC3 | Record Consultation | Healthcare Professional | Fully dressed |
| UC4 | Add Patient to Waiting List | Administrative Staff | Fully dressed |
| UC5 | Manage Waiting List | Administrative Staff | Fully dressed |
| UC6 | Cancel Appointment | Administrative Staff | Fully dressed |
| UC7 | Offer Available Appointment | Administrative Staff | Fully dressed |
| UC8 | Make Availability | Administrative Staff | Fully dressed |
| UC9 | Import Availability | Administrative Staff | Fully dressed |
| UC10 | Export Availability | Administrative Staff | Fully dressed |
| UC11 | Search Patient | Administrative Staff | Fully dressed |
| UC12 | Issue Referral | Healthcare Professional | Fully dressed |
| UC13 | Manage Professional Availability | Administrative Staff | Fully dressed |
| UC14 | Export Appointments to iCalendar | Administrative Staff | Fully dressed |
| UC15 | Search Availability | Administrative Staff | Brief |
| UC16 | Confirm Appointment | Administrative Staff | Brief |
| UC17 | Reschedule Appointment | Administrative Staff | Brief |
| UC18 | Manage Patient Registration | Administrative Staff | Brief |
| UC19 | Manage Healthcare Professional Profile | Administrative Staff | Brief |
| UC20 | Manage Resources | Administrative Staff | Brief |
| UC21 | View Patient Clinical Record | Healthcare Professional | Brief |
| UC22 | Update Referral Status | Healthcare Professional | Brief |
| UC23 | Register Medical Service | Administrative Staff | Brief |
| UC24 | Request Follow-up Appointment | Healthcare Professional | Brief |

# Fully dressed use cases (critical)

## Use case UC1: Request Appointment

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Patient: Wants a suitable appointment.

Administrative Staff: Wants a valid request with no professional, patient or resource conflict.

Healthcare Professional: Wants enough time for the service.

Clinic: Wants every required resource reserved for the appointment and no protected information disclosed.

**Preconditions:** Administrative Staff is identified and may request appointments. The Patient is registered.

**Success Guarantee (Postconditions):** One appointment is recorded as requested (not yet confirmed) with its request channel. The selected availability and all required resources are allocated for the service interval. A referral used for the booking is linked to the appointment and remains usable.

**Main success scenario (or basic flow):**

1. The Patient asks Administrative Staff for an appointment, at the clinic or by phone.
2. Administrative Staff enters identifying criteria for the Patient.
3. The System presents the matching patients, and Administrative Staff selects the intended Patient.
4. Administrative Staff requests openings for a service and a date range, optionally narrowing by professional, location or specialty.
5. The System presents candidate times and locations with their professionals. It holds no capacity.
6. Administrative Staff chooses a candidate and requests it, stating the request channel and supplying a referral when the service requires one.
7. The System rechecks that the full service interval starts in the future, fits the selected availability, has no scheduling conflict and can be allocated all required resources. It checks any required or supplied referral.
8. The System records the appointment, its channel and the required resource allocations together, and presents the appointment identifier with the status requested.

**Extensions (or alternative flows):**

If the Patient's identity is already known, Administrative Staff does not search for the Patient.

If the Patient makes the request directly, the Patient acts only on their own record and no patient search takes place.

If no patient is found, Administrative Staff revises the criteria or stops. The System does not register a new patient as part of the request.

If no availability is found, Administrative Staff changes the filters or stops. The Patient may ask for a place on the waiting list instead. No appointment is created.

If Administrative Staff is filling a specific waiting-list entry, Administrative Staff identifies that entry with the request. The System checks that the entry belongs to the selected Patient, is still eligible and matches the booking. When no referral is supplied, the System uses the referral on the entry, if any. A supplied referral cannot replace the referral on the entry. On success the System marks only that entry accepted together with the appointment and presents the accepted entry. A Patient cannot fill a waiting-list entry directly.

If the waiting-list entry is missing, ineligible or does not match the booking, the System rejects the whole request and accepts no entry.

If the selected slot is taken, ineligible or overlapping, the System rejects the request. Administrative Staff may search again.

If a required resource is unavailable, the System rejects the request without reserving any other resource.

If a required referral is missing or invalid, the System indicates the error. Administrative Staff may retry with a usable referral.

If the input is invalid, the actor is not authorized, or the appointment or its audit record cannot be saved, the System indicates the failure. No appointment or allocation is created, no referral or waiting-list entry changes, and no protected information is disclosed.

**Special requirements:** A Patient sees only their own information. Administrative Staff see scheduling and identity information, not clinical content.

**Technology and Data Variations List:** The request channel is clinic or phone.

**Open issues:** Billing and payment for an appointment are outside the scope of the System.

## Use case UC2: Register Patient Arrival

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Patient: Wants their arrival recorded once.

Healthcare Professional: Wants a reliable arrival time.

Clinic: Wants a trace of who registered the arrival.

**Preconditions:** Administrative Staff is identified and may look up appointments and register arrivals. The Patient's appointment is confirmed.

**Success Guarantee (Postconditions):** The selected appointment has an arrival time in clinic local time and a link to the Administrative Staff member who recorded it. Its status remains confirmed.

**Main success scenario (or basic flow):**

1. The Patient arrives for an appointment and asks Administrative Staff to check them in.
2. Administrative Staff enters identifying criteria for the Patient.
3. The System presents the matching patients, and Administrative Staff selects the intended Patient.
4. Administrative Staff requests the Patient's appointments for the applicable date.
5. The System presents the scheduling details, status and any arrival time of each appointment.
6. Administrative Staff selects the appointment and requests that the arrival be recorded.
7. The System checks that the appointment exists, that Administrative Staff may register arrivals, that the appointment is confirmed, that its date is today at the clinic, and that no arrival is already recorded.
8. The System records the arrival time and the link to Administrative Staff, and presents the appointment identifier, the arrival time and the unchanged status.

**Extensions (or alternative flows):**

If no patient is found, Administrative Staff retries with corrected criteria or stops.

If no appointment is found, Administrative Staff verifies the Patient and the date or stops.

If the appointment does not exist or Administrative Staff is not allowed to register arrivals, the System rejects the request.

If the appointment is not confirmed, the System rejects the request. Registering an arrival does not confirm the appointment.

If the appointment is not today at the clinic, the System rejects the request.

If an arrival is already recorded, the System indicates this and presents the original arrival time. It does not record a new one.

If the arrival or its audit record cannot be saved, the System indicates the failure and records no arrival. Administrative Staff may retry.

**Special requirements:** A rejected request never overwrites an arrival time, changes the appointment status or creates a consultation.

**Technology and Data Variations List:** …

**Open issues:** …

## Use case UC3: Record Consultation

**Primary Actor:** Healthcare Professional

**Stakeholders and Interests:**

Patient: Wants their clinical record accurate and protected.

Healthcare Professional: Wants the encounter saved and the appointment closed.

Clinic: Wants a single consultation for each appointment.

**Preconditions:** The Healthcare Professional is identified, is assigned to the appointment and has the Patient in their care scope. The Patient has a clinical record. The appointment is confirmed and the Patient's arrival is recorded.

**Success Guarantee (Postconditions):** The consultation is linked to the appointment and to the Patient's clinical record. The appointment is completed. Any additional free-text notes are kept with the appointment.

**Main success scenario (or basic flow):**

1. The Healthcare Professional has seen the Patient, selects the appointment and submits the consultation information: observations, diagnoses, treatment recommendations and follow-up requirements, of which at least one is filled in. The Healthcare Professional may add free-text notes.
2. The System checks the Healthcare Professional's assignment and care scope, the appointment and its arrival, the Patient's clinical record and the submitted information. It checks that no consultation is already linked to the appointment.
3. The System records the consultation and completes the appointment together, and saves any additional notes with the appointment.
4. The System presents the consultation identifier and the completed status.

**Extensions (or alternative flows):**

If the clinical record is missing, the System rejects the recording.

If the Healthcare Professional is not assigned to the appointment or lacks care scope, the System rejects the recording.

If the appointment is not confirmed or the arrival is not recorded, the System rejects the recording.

If a consultation is already linked to the appointment, the System rejects the recording.

If the consultation information is empty or invalid, the System indicates the error.

If the consultation or its audit record cannot be saved, the System indicates the failure. No consultation is recorded and the appointment is not completed.

**Special requirements:** Clinical content is shown only to a Healthcare Professional who has the Patient in their care scope.

**Technology and Data Variations List:** Additional notes are free text.

**Open issues:** Structured prescriptions and transfer of information to the public health insurer or to pharmacies are outside the scope of the System.

## Use case UC4: Add Patient to Waiting List

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Patient: Wants their request and preferences recorded when no appointment is available.

Administrative Staff: Wants a waiting-list entry that can later be matched to an opening.

Clinic: Wants no entry created while a matching opening exists.

**Preconditions:** Administrative Staff is identified and may add patients to the waiting list. The Patient is registered and identified.

**Success Guarantee (Postconditions):** One waiting-list entry is recorded as waiting for the Patient with the service, the clinic, the preferences, any referral and an initial priority. No appointment is booked and no capacity is held.

**Main success scenario (or basic flow):**

1. The Patient asks Administrative Staff for an appointment for a service.
2. Administrative Staff requests openings for the service with the relevant filters.
3. The System indicates that no availability matches.
4. The Patient asks to be placed on the waiting list.
5. Administrative Staff requests a waiting-list place for the Patient for the service and clinic, supplying at least one preference (professional, specialty or date) and optionally a referral.
6. The System checks the Patient's identity, the actor's permission and the criteria, and checks again that no matching availability exists.
7. The System records the entry as waiting and presents its identifier, status and initial priority.

**Extensions (or alternative flows):**

If the Patient makes the request directly, the Patient acts only for themselves.

If availability is found by the search, the actor may request an appointment instead and no entry is created.

If a matching opening exists when the place is requested, the System rejects the request. It does not book the opening automatically.

If the Patient is not found, the preferences or the referral are invalid, or the actor is not authorized, the System indicates the error and creates no entry. The actor may correct the information or stop.

If the entry or its audit record cannot be saved, the System indicates the failure and creates no entry.

**Special requirements:** …

**Technology and Data Variations List:** …

**Open issues:** …

## Use case UC5: Manage Waiting List

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Patient: Wants their place kept unless they ask to leave the list.

Administrative Staff: Wants to change priorities and remove single entries without affecting other requests.

Clinic: Wants waiting patients ordered by priority.

**Preconditions:** Administrative Staff is identified and may manage the waiting list. The waiting-list entry exists and is still waiting.

**Success Guarantee (Postconditions):** Only the selected entry is changed: it has the new priority, or it is marked removed. No appointment is booked and no capacity is held.

**Main success scenario (or basic flow):**

1. Administrative Staff needs to change the rank of a waiting Patient, selects the waiting-list entry and supplies a new priority.
2. The System checks the actor's permission, the entry and the new priority.
3. The System records the new priority and presents it.

**Extensions (or alternative flows):**

If Administrative Staff asks to remove the entry instead, the System marks the entry removed and presents the result.

If two entries have the same priority, the System does not impose an order between them.

If the entry does not exist or is no longer waiting, the System rejects the request.

If the new priority is invalid or the actor is not authorized, the System indicates the error.

If the change or its audit record cannot be saved, the System indicates the failure and the entry keeps its priority and status.

**Special requirements:** …

**Technology and Data Variations List:** …

**Open issues:** …

## Use case UC6: Cancel Appointment

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Patient: Wants an unambiguous cancellation.

Administrative Staff: Wants to know which opening was released and which waiting patients could take it.

Clinic: Wants released capacity to be reusable.

Waiting patients: Want released openings offered in priority order.

**Preconditions:** Administrative Staff is identified and may cancel appointments. The appointment exists and is in a state that allows cancellation.

**Success Guarantee (Postconditions):** The appointment is cancelled. The professional's time and the allocated resources are released. No offer is started and no capacity is held for a waiting patient.

**Main success scenario (or basic flow):**

1. The Patient asks Administrative Staff to cancel an appointment.
2. Administrative Staff selects the appointment and requests its cancellation.
3. The System checks the appointment, the actor's permission and that the appointment can be cancelled.
4. The System marks the appointment cancelled and releases the professional's time and the allocated resources together.
5. The System presents the cancellation confirmation, the released slot and the eligible waiting-list entries in highest-priority-first order.

**Extensions (or alternative flows):**

If the Patient cancels directly, the Patient may cancel only their own appointment, and the System presents only the cancellation confirmation.

If Administrative Staff cancels without a request from the Patient, the scenario starts when Administrative Staff selects the appointment.

If no waiting-list entry is eligible, the System presents an empty list.

If the appointment does not exist, the actor is not authorized or the appointment cannot be cancelled in its current state, the System rejects the cancellation.

If the cancellation or its audit record cannot be saved, the System indicates the failure. The appointment and its allocations remain as before and no capacity is released.

**Special requirements:** The list of waiting-list entries is shown only to Administrative Staff.

**Technology and Data Variations List:** …

**Open issues:** …

## Use case UC7: Offer Available Appointment

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Waiting patients: Want offers in priority order and want to stay on the list after declining.

Administrative Staff: Wants to fill an open slot from the waiting list.

Clinic: Wants released capacity reused without double booking.

**Preconditions:** Administrative Staff is identified and may view waiting-list entries and book for waiting patients. An open slot is known and the eligible waiting-list entries for it have been presented in priority order.

**Success Guarantee (Postconditions):** The offer and its outcome are recorded. On acceptance one new appointment is recorded as requested with its resource allocations, and only the offered waiting-list entry is marked accepted.

**Main success scenario (or basic flow):**

1. Administrative Staff wants to fill an open slot and records an offer of that slot for the highest-priority eligible waiting-list entry not yet contacted in this round.
2. The System checks the slot and resource capacity, the eligibility of the entry (including any referral rule) and its priority. It records the offer without holding capacity or allocating resources.
3. Administrative Staff contacts the Patient by phone, and the Patient accepts.
4. Administrative Staff records the acceptance for that entry and slot.
5. The System resolves any required referral and checks the booking and the entry again.
6. The System records the new appointment and its resource allocations and marks the entry accepted, all together.
7. The System presents the new appointment and the offer outcome, and Administrative Staff ends the round.

**Extensions (or alternative flows):**

If no waiting-list entry is eligible, Administrative Staff stops and the slot stays open.

If several entries share the highest priority, Administrative Staff chooses among them.

If the offer is not valid for the entry or the slot, the System rejects the offer and records nothing.

If the Patient declines, Administrative Staff records the decline. The System records the outcome without checking capacity again, booking an appointment or allocating resources. The entry stays on the waiting list for later rounds and is not contacted again in this round. Administrative Staff may continue with the next eligible entry.

If the slot is no longer available when the acceptance is recorded, the System rejects the acceptance, creates no appointment and leaves the entry unchanged. Administrative Staff stops.

If a required resource is unavailable or the referral or the entry is no longer valid when the acceptance is recorded, the System rejects the acceptance, creates no appointment and leaves the entry unchanged. Administrative Staff may continue with the next eligible entry.

If the appointment or its audit record cannot be saved, the System indicates the failure, creates no appointment and leaves the entry unchanged.

**Special requirements:** An offer never holds the slot or its resources.

**Technology and Data Variations List:** The Patient is contacted by phone, outside the System.

**Open issues:** …

## Use case UC8: Make Availability

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Administrative Staff: Wants accurate recurring offerings for a professional.

Healthcare Professional: Wants their availability published as agreed.

Patient: Wants dependable availability to book against.

Clinic: Wants overlapping availability rejected.

**Preconditions:** Administrative Staff is identified and may create availability. The Healthcare Professional practises at the clinic location.

**Success Guarantee (Postconditions):** One schedule and all of its generated slots are recorded together. No slot reserves an appointment or a clinic resource.

**Main success scenario (or basic flow):**

1. Administrative Staff needs to publish a professional's recurring availability and enters the professional, the clinic location, an inclusive date range, the recurrence (a set of weekdays, or a day of the month), the daily start and end times and the slot length.
2. The System validates the information and expands the recurrence into whole slots, skipping any month that does not have the requested day.
3. The System checks every generated interval against the professional's existing availability.
4. The System records the schedule and its slots together and presents the schedule identifier and the generated slots.

**Extensions (or alternative flows):**

If the professional or the location is unknown, the System indicates the error.

If the date range, the recurrence, the times or the slot length are invalid, the System rejects the request. The daily start must be before the daily end, and the daily interval must divide exactly into slots of a positive length.

If any generated interval overlaps existing availability, the System rejects the whole request.

If the recurrence has no occurrence in the date range, the System records the schedule with no slots.

If the actor is not authorized, or the schedule or its audit record cannot be saved, the System indicates the failure and records neither the schedule nor any slot.

**Special requirements:** …

**Technology and Data Variations List:** The recurrence is weekly (a set of weekdays) or monthly (a day of the month). The slot length is given in minutes.

**Open issues:** …

## Use case UC9: Import Availability

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Administrative Staff: Wants to load availability received in a known file format.

Clinic: Wants the whole file loaded or nothing, and existing bookings left intact.

Patient: Wants dependable availability to book against.

**Preconditions:** Administrative Staff is identified and may import availability. Administrative Staff has an availability file.

**Success Guarantee (Postconditions):** A one-off availability slot is recorded for every record in the file. A professional is recorded for every record that matches no existing professional. Existing professionals, slots and appointments are unchanged.

**Main success scenario (or basic flow):**

1. Administrative Staff receives an availability file and requests its import, identifying the file.
2. The System reads the file and validates every record.
3. The System matches each record to an existing professional by first name, last name, title and specialty, and checks the new intervals for duplicates and overlaps.
4. The System records the new professionals and the new slots together and presents how many of each were added.

**Extensions (or alternative flows):**

If the file cannot be read, the System indicates the error.

If the header or a record is invalid, the System rejects the whole import and indicates the record concerned. Administrative Staff may correct the file and retry.

If an interval duplicates or overlaps another interval, the System rejects the whole import.

If a record matches more than one professional, the System rejects the whole import.

If a record matches no professional, the System records a new professional for it. The new professional has no verified license.

If the actor is not authorized, or the import or its audit record cannot be saved, the System indicates the failure and adds no professional and no slot.

**Special requirements:** …

**Technology and Data Variations List:** The availability file is UTF-8 CSV with the fields First Name, Last Name, Title, Specialty, Date, Start, End, in that order. Professionals are matched ignoring letter case and surrounding spaces.

**Open issues:** …

## Use case UC10: Export Availability

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Administrative Staff: Wants a full availability extract for use elsewhere.

Patient: Wants their booking and clinical information kept out of the extract.

Clinic: Wants the extract in the same format that it can import.

**Preconditions:** Administrative Staff is identified and may export availability.

**Success Guarantee (Postconditions):** An availability file exists at the chosen destination. It holds every availability slot, including past and booked ones, and no patient or booking information. No professional, slot or appointment is changed.

**Main success scenario (or basic flow):**

1. Administrative Staff needs an availability extract and requests the export, identifying the destination.
2. The System writes every availability slot to the destination.
3. The System indicates success and presents the number of slots exported.

**Extensions (or alternative flows):**

If the destination cannot be written, the System indicates the failure. No professional, slot or appointment is changed.

If the actor is not authorized, the System rejects the export.

**Special requirements:** …

**Technology and Data Variations List:** The availability file is UTF-8 CSV with the fields First Name, Last Name, Title, Specialty, Date, Start, End, in that order.

**Open issues:** …

## Use case UC11: Search Patient

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Administrative Staff: Wants to find the intended patient.

Patient: Wants protection from disclosure and from being confused with another patient.

**Preconditions:** Administrative Staff is identified.

**Success Guarantee (Postconditions):** Administrative Staff has the identifying information of the matching patients and has selected the intended Patient. No patient, appointment, referral or clinical information is changed. No appointment or clinical record is opened.

**Main success scenario (or basic flow):**

1. Administrative Staff needs to identify a registered patient and enters at least one criterion: insurance number, birth date, phone number, first name or last name.
2. The System finds the patients that match all the criteria entered. Names may match partially.
3. The System records the search for audit and presents the identifier, name and birth date of each matching patient.
4. Administrative Staff selects the intended Patient.

**Extensions (or alternative flows):**

If no patient matches, the System presents an empty result. Administrative Staff revises the criteria or stops.

If several patients match, Administrative Staff chooses one or refines the criteria. The System does not choose for the actor.

If the criteria are invalid or the actor is not authorized, the System rejects the search and discloses no patient information.

If the audit record cannot be retained, the System presents no patient information.

**Special requirements:** The result contains no clinical content.

**Technology and Data Variations List:** …

**Open issues:** …

## Use case UC12: Issue Referral

**Primary Actor:** Healthcare Professional

**Stakeholders and Interests:**

Patient: Wants a usable referral for appropriate care.

Healthcare Professional: Wants the referral attributed to them.

Administrative Staff: Wants to validate a referral when booking without seeing the clinical reason.

**Preconditions:** The Healthcare Professional is identified and may issue referrals for the Patient. The Patient is registered.

**Success Guarantee (Postconditions):** An active referral is recorded for the Patient with the referring Healthcare Professional, exactly one requested specialty or professional, the clinical reason and any priority. No appointment is created.

**Main success scenario (or basic flow):**

1. The Healthcare Professional decides that the Patient should be referred, selects the Patient and enters one requested target (a specialty or a professional), the clinical reason and optionally a priority.
2. The System checks the Healthcare Professional's authority and identity, the target and the referral details, and derives the referral type from the target.
3. The System records the active referral for the Patient under the Healthcare Professional and presents the referral identifier.

**Extensions (or alternative flows):**

If no target or both targets are entered, the System rejects the request. The Healthcare Professional corrects the information or stops.

If the Patient, the specialty or the professional does not exist, the System indicates the error.

If the priority is not a positive number, the System indicates the error.

If the Healthcare Professional is not identified or not authorized, the System issues no referral.

If the referral is issued by a registered professional from outside the clinic, the System records it in the same way and gives that professional no access to the clinic's records.

If the referral or its audit record cannot be saved, the System indicates the failure and records no referral.

**Special requirements:** The clinical reason is not shown to Administrative Staff. The clinical priority of a referral is not a waiting-list rank.

**Technology and Data Variations List:** The referral type is specialty or professional.

**Open issues:** …

## Use case UC13: Manage Professional Availability

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Administrative Staff: Wants an accurate view of a professional's offerings.

Healthcare Professional: Wants to review their own offerings.

Patient: Wants their information kept out of the availability view.

Clinic: Wants existing appointments to stay valid.

**Preconditions:** The actor is identified. Administrative Staff may review the offerings of any professional of the clinic. A Healthcare Professional may review only their own.

**Success Guarantee (Postconditions):** The actor has seen the availability of the professional for the date range. No schedule, slot or appointment is changed, and no capacity is booked or held.

**Main success scenario (or basic flow):**

1. Administrative Staff needs to review a professional's offerings and enters the professional and an inclusive date range.
2. The System checks that the actor may review that professional's offerings.
3. The System presents the professional's availability in the date range, including available, booked and blocked slots.

**Extensions (or alternative flows):**

If a Healthcare Professional performs the review, the professional entered must be themselves.

If the professional has no offerings in the date range, the System presents an empty result.

If the professional or the date range is invalid, the System indicates the error.

If the actor is not authorized, the System rejects the request and presents no availability.

**Special requirements:** The availability view contains no patient or clinical information.

**Technology and Data Variations List:** …

**Open issues:** Editing, blocking and deleting existing slots are not part of this use case.

## Use case UC14: Export Appointments to iCalendar

**Primary Actor:** Administrative Staff

**Stakeholders and Interests:**

Patient: Wants their appointments in an external calendar without confidential information.

Healthcare Professional: Wants their appointments in an external calendar.

Administrative Staff: Wants an export that can be verified and shared with the intended recipient.

**Preconditions:** Administrative Staff is identified and may export appointments.

**Success Guarantee (Postconditions):** A calendar file exists at the chosen destination. It holds only the matching requested, confirmed and rescheduled appointments that start on or after the start date. Completed and cancelled appointments are left out. No appointment is changed.

**Main success scenario (or basic flow):**

1. Administrative Staff needs a calendar of appointments and selects exactly one criterion (a professional, a patient or a referral type), optionally a start date, and the destination.
2. The System validates the selection and finds the matching appointments from the start date onward.
3. The System prepares one calendar event for each appointment using only scheduling information, and records the export for audit.
4. The System writes the calendar file to the destination and presents the number of appointments exported.

**Extensions (or alternative flows):**

If no start date is given, the System uses today's date at the clinic.

If the selection or the date is invalid, or the actor is not authorized, the System rejects the export and discloses no appointment information.

If no appointment matches, the System writes a calendar with no events and presents a count of zero.

If the audit record cannot be retained, the System writes no file.

If the file cannot be written, the System indicates the failure and does not report the export as completed.

**Special requirements:** The calendar contains no clinical notes, diagnoses or insurance details. An export by professional or by referral type also leaves out patient names.

**Technology and Data Variations List:** The calendar file is in iCalendar (.ics) format. The referral type is specialty or professional.

**Open issues:** Loading the file into an external calendar is done outside the System.

# Brief use cases (non-critical)

## Use case UC15: Search Availability

Administrative Staff, a Patient or a Healthcare Professional looks for a suitable opening for a registered service. The actor enters the service and a date range and may narrow the search by professional or specialty. The System checks the filters and the schedule and resource capacity, then presents the matching openings. The search reserves nothing, changes nothing and presents no information about other patients; a later booking still checks patient conflicts and referrals. If the service or a filter is unknown or the input is invalid, the System rejects the search. If no opening matches, the actor may try other filters or stop.

## Use case UC16: Confirm Appointment

Administrative Staff confirms an expected booking for a Patient and a Healthcare Professional. Administrative Staff selects an existing appointment that is requested or rescheduled. The System checks the actor's authority and the booking, records the appointment as confirmed and presents the new status. No arrival and no consultation is recorded. If the appointment does not exist, the actor is not authorized, the appointment is not in a status that can be confirmed, or the change cannot be saved, the System rejects the confirmation and the appointment and its reservations stay as they were.

## Use case UC17: Reschedule Appointment

Administrative Staff moves an existing appointment to another opening for the same Patient and service. The appointment must not be cancelled or completed, and the Patient must not have arrived. Administrative Staff selects the appointment and a replacement opening. The System checks the new interval and the referral and resource requirements, replaces the reservations and presents the appointment, which now refers to the new slot, interval, professional and allocations and has the status rescheduled. Administrative Staff may confirm it again afterwards. If the appointment cannot be moved or the replacement opening fails a check, the System rejects the request and the original appointment keeps its slot and reservations.

## Use case UC18: Manage Patient Registration

Administrative Staff registers a new Patient or updates an existing registration, so that the Patient's bookings and clinical record stay linked to one identity. Administrative Staff enters the Patient's name, birth date, phone number, coverage type and optionally an insurance number. The System validates the information, records the registration and presents the patient identifier. For a new Patient the System also creates the clinical record; an update keeps the same patient identifier and links. If the insurance number is already registered, the information is invalid, or the registration to update does not exist, the System rejects the request and records nothing; Administrative Staff may correct the information.

## Use case UC19: Manage Healthcare Professional Profile

Administrative Staff maintains the professional identities used for scheduling and referrals: a clinic professional's profile, a registered professional from outside the clinic who issues referrals, or an update to an existing clinic profile. Administrative Staff enters the name, license and professional type and, for a clinic professional, the clinic profile details. The System checks the information, records the profile under a stable professional identifier and presents it. No availability is created. A registered outside professional can issue referrals but cannot be booked at the clinic. If the information is invalid, the license conflicts with another profile, or the profile to update does not exist, the System rejects the request and availability, bookings and referrals stay as they were.

## Use case UC20: Manage Resources

Administrative Staff maintains the rooms, equipment and assisting roles that appointments depend on. Administrative Staff creates or updates a resource by entering its type, name and status, and a role where appropriate. The System checks the information against the appointments that already use the resource and records it. Administrative Staff may also set or remove the requirement of a service for a resource. Existing bookings are not reallocated. If a reference is unknown, the role or quantity is invalid, or the change would invalidate an existing reservation, the System rejects the request and capacities and reservations stay as they were. If the service does not exist yet, Administrative Staff registers the service first.

## Use case UC21: View Patient Clinical Record

A Healthcare Professional of the clinic consults the clinical record of a Patient in their care scope, that is, a Patient whose arrived or completed appointment is assigned to them. The Healthcare Professional requests the Patient's record. The System checks the Patient, the record and the care scope, records the access for audit and presents the consultations, the additional notes and the related referrals with any clinical priority. The record is not changed. If the Patient or the record does not exist, the Healthcare Professional lacks care scope, or the audit record cannot be retained, the System rejects the request and presents no clinical content.

## Use case UC22: Update Referral Status

The Healthcare Professional who issued a referral deactivates or reactivates it, which decides whether it can be used for future bookings. The Healthcare Professional identifies the referral and the wanted status. The System checks that the referral exists and that the actor is its issuer, records the new status and presents it. Existing links between the referral and appointments stay intact. If the referral does not exist, the actor is not its issuer, or the change cannot be saved, the System rejects the request and the referral and the bookings stay as they were.

## Use case UC23: Register Medical Service

Administrative Staff adds a service that patients can request and clinic professionals can provide. Administrative Staff enters the service name, its duration in minutes and whether it requires a referral. The System validates the name and the positive duration, records the service and presents its identifier and details. The service is then available for scheduling; no slot and no appointment is created. If the name is already used, the information is missing or invalid, or the service cannot be saved, the System rejects the request and the catalogue of services and the bookings stay as they were.

## Use case UC24: Request Follow-up Appointment

After recording a consultation that calls for further care, the Healthcare Professional arranges a follow-up appointment for the same Patient. The Healthcare Professional looks for suitable openings and requests a chosen slot, identifying the consultation. The System takes the Patient from that consultation, checks the scheduling, referral and resource rules again and records a separate appointment with the status requested. If no opening is found or a check fails, the System creates no follow-up appointment and the recorded consultation stays as it is; the Healthcare Professional may search again, or the Patient may ask for a place on the waiting list.
