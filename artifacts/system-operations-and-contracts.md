# Appointment Tracking System: system operations and operation contracts

The system operations are the system events of the system sequence diagrams, one diagram per use case in the [fully dressed use cases](fully-dressed-use-cases.md). Each system operation has one contract. The contracts refer to the concepts, attributes and associations of the [domain model](models/domain-model.png).

## System operations

- searchPatient(firstName, lastName, dateOfBirth, phone, healthInsuranceNumber)
- searchAvailability(serviceId, professionalId, specialtyName, fromDate, toDate)
- requestAppointment(patientId, serviceId, slotId, channel, referralId, entryId)
- searchAppointment(patientId, date)
- registerArrival(appointmentId)
- viewClinicalRecord(patientId)
- recordConsultation(appointmentId, observations, diagnoses, treatmentRecommendations, followUpRequirements, additionalNotes)
- requestFollowUp(consultationId, serviceId, slotId, referralId)
- joinWaitingList(patientId, serviceId, professionalId, specialtyName, fromDate, toDate, referralId)
- changeWaitingListPriority(entryId, priorityRank)
- removeWaitingListEntry(entryId)
- cancelAppointment(appointmentId)
- contactWaitingList(action, entryId, slotId)
- makeAvailability(professionalId, fromDate, toDate, recurrence, weekdays, dayOfMonth, startTime, endTime, slotMinutes)
- importAvailability(sourcePath)
- exportAvailability(destinationPath)
- confirmAppointment(appointmentId)
- rescheduleAppointment(appointmentId, slotId)
- registerPatient(firstName, lastName, dateOfBirth, phone, healthInsuranceNumber, coverageType)
- updatePatient(patientId, firstName, lastName, dateOfBirth, phone, healthInsuranceNumber, coverageType)
- registerProfessional(firstName, lastName, title, specialtyName, licenseNumber, professionalType)
- registerExternalProfessional(firstName, lastName, licenseNumber, professionalType)
- updateProfessional(professionalId, firstName, lastName, title, specialtyName, licenseNumber, professionalType)
- viewOfferings(professionalId, fromDate, toDate)
- manageResource(resourceId, type, name, status, roleType)
- requireResource(serviceId, resourceId, quantity)
- issueReferral(patientId, targetKind, target, clinicalReason, priority)
- updateReferralStatus(referralId, active)
- exportAppointmentsToICal(selector, fromDate, destinationPath)
- registerService(name, durationMinutes, requiresReferral)

## Operation contracts

### Contract CO1: searchPatient

**Operation:** searchPatient (firstName: String, lastName: String, dateOfBirth: Date, phone: String, healthInsuranceNumber: String)

**Cross References:** Use Cases: UC1 Request Appointment, UC11 Search Patient.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- At least one of firstName, lastName, dateOfBirth, phone and healthInsuranceNumber is given.

**Postconditions:**

- An AuditRecord instance was created for each Patient that matched the search, or a single AuditRecord instance where no Patient matched (instance creation).
- Each new AuditRecord was associated with the acting Person (association formed).
- Each new AuditRecord created for a matching Patient was associated with that Patient (association formed).
- No other instance was created or deleted, no other association was formed or broken, and no attribute was modified.

### Contract CO2: searchAvailability

**Operation:** searchAvailability (serviceId: String, professionalId: String, specialtyName: String, fromDate: Date, toDate: Date)

**Cross References:** Use Cases: UC1 Request Appointment, UC15 Search Availability.

**Preconditions:**

- A MedicalService with serviceId exists.
- A given professionalId identifies a ClinicProfessional.
- A given specialtyName names a Specialty.
- fromDate is not after toDate.

**Postconditions:**

- No instance was created or deleted, no association was formed or broken, and no attribute was modified.

### Contract CO3: requestAppointment

**Operation:** requestAppointment (patientId: String, serviceId: String, slotId: String, channel: RequestChannel, referralId: String, entryId: String)

**Cross References:** Use Cases: UC1 Request Appointment.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A Patient with patientId exists.
- A MedicalService with serviceId exists.
- An AvailabilitySlot with slotId exists, its status is available and it starts in the future.
- The durationMinutes of the MedicalService fits within the AvailabilitySlot.
- Neither the Patient nor the ClinicProfessional offering the AvailabilitySlot has another Appointment that is not cancelled and overlaps the requested time.
- Every Resource required by the MedicalService has status available and is not allocated to another Appointment that is not cancelled and overlaps the requested time.
- A Referral is given when the requiresReferral of the MedicalService is true.
- A given Referral is active, its Patient is the Patient, and its requestedProfessional is the ClinicProfessional offering the AvailabilitySlot or its requestedSpecialty is that professional's Specialty.
- A given WaitingListEntry has status waiting, belongs to the Patient, and its MedicalService and preferences match the AvailabilitySlot.

**Postconditions:**

- An Appointment instance a was created (instance creation).
- a.date, a.startTime and a.endTime were set from the date and startTime of the AvailabilitySlot and the durationMinutes of the MedicalService (attribute modification).
- a.status was set to requested (attribute modification).
- a.channel was set to channel (attribute modification).
- a.requestedBy was set to staff (attribute modification).
- a was associated with the Patient, based on patientId match (association formed).
- a was associated with the MedicalService, based on serviceId match (association formed).
- a was associated with the AvailabilitySlot, based on slotId match, and with the ClinicProfessional and ClinicLocation of that slot (association formed).
- a was associated with the given Referral, based on referralId match (association formed).
- a was associated with every Resource required by the MedicalService (association formed).
- The status of the AvailabilitySlot was set to booked (attribute modification).
- The closed attribute of a WaitingListRound of the AvailabilitySlot that was not closed became true (attribute modification).
- a was associated with the given WaitingListEntry w, based on entryId match (association formed).
- w.status was set to accepted (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO4: searchAppointment

**Operation:** searchAppointment (patientId: String, date: Date)

**Cross References:** Use Cases: UC2 Register Patient Arrival.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A Patient with patientId exists.

**Postconditions:**

- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- ar was associated with the Patient with patientId (association formed).
- No other instance was created or deleted, no other association was formed or broken, and no attribute was modified.

### Contract CO5: registerArrival

**Operation:** registerArrival (appointmentId: String)

**Cross References:** Use Cases: UC2 Register Patient Arrival.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- An Appointment with appointmentId exists.
- The status of the Appointment is confirmed.
- The Appointment is scheduled for today.
- The Appointment has no arrivalTime.

**Postconditions:**

- a.arrivalTime was set to the current time, where a is the Appointment with appointmentId (attribute modification).
- a was associated with the AdministrativeStaff member who registered the arrival (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- ar was associated with the Patient of a (association formed).

### Contract CO6: viewClinicalRecord

**Operation:** viewClinicalRecord (patientId: String)

**Cross References:** Use Cases: UC21 View Patient Clinical Record.

**Preconditions:**

- The actor is a ClinicProfessional.
- A Patient with patientId exists and has a ClinicalRecord.
- The ClinicProfessional conducts an Appointment of the Patient that is completed, or confirmed with an arrivalTime.

**Postconditions:**

- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- ar was associated with the Patient with patientId (association formed).
- No other instance was created or deleted, no other association was formed or broken, and no attribute was modified.

### Contract CO7: recordConsultation

**Operation:** recordConsultation (appointmentId: String, observations: String, diagnoses: String, treatmentRecommendations: String, followUpRequirements: String, additionalNotes: String)

**Cross References:** Use Cases: UC3 Record Consultation.

**Preconditions:**

- An Appointment with appointmentId exists.
- The actor is the ClinicProfessional who conducts the Appointment.
- The status of the Appointment is confirmed and it has an arrivalTime.
- The Appointment has no Consultation.
- The Patient of the Appointment has a ClinicalRecord.
- At least one of observations, diagnoses, treatmentRecommendations and followUpRequirements is given.

**Postconditions:**

- A Consultation instance c was created (instance creation).
- c.observations was set to observations (attribute modification).
- c.diagnoses was set to diagnoses (attribute modification).
- c.treatmentRecommendations was set to treatmentRecommendations (attribute modification).
- c.followUpRequirements was set to followUpRequirements (attribute modification).
- c was associated with the Appointment a, based on appointmentId match (association formed).
- c was associated with the ClinicalRecord of the Patient of a (association formed).
- a.status was set to completed (attribute modification).
- a.notes was set to additionalNotes (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- ar was associated with the Patient of a (association formed).

### Contract CO8: requestFollowUp

**Operation:** requestFollowUp (consultationId: String, serviceId: String, slotId: String, referralId: String)

**Cross References:** Use Cases: UC24 Request Follow-up Appointment.

**Preconditions:**

- A Consultation with consultationId exists.
- The actor is the ClinicProfessional who conducts the Appointment of the Consultation.
- A MedicalService with serviceId exists.
- An AvailabilitySlot with slotId exists, its status is available and it starts in the future.
- The durationMinutes of the MedicalService fits within the AvailabilitySlot.
- Neither the Patient of the Consultation nor the ClinicProfessional offering the AvailabilitySlot has another Appointment that is not cancelled and overlaps the requested time.
- Every Resource required by the MedicalService has status available and is not allocated to another Appointment that is not cancelled and overlaps the requested time.
- A Referral is given when the requiresReferral of the MedicalService is true.
- A given Referral is active, its Patient is the Patient, and its requestedProfessional is the ClinicProfessional offering the AvailabilitySlot or its requestedSpecialty is that professional's Specialty.

**Postconditions:**

- An Appointment instance a was created (instance creation).
- a.date, a.startTime and a.endTime were set from the date and startTime of the AvailabilitySlot and the durationMinutes of the MedicalService (attribute modification).
- a.status was set to requested (attribute modification).
- a.channel was set to CLINIC (attribute modification).
- a.requestedBy was set to staff (attribute modification).
- a was associated with the Consultation, based on consultationId match (association formed).
- a was associated with the Patient of the Consultation (association formed).
- a was associated with the MedicalService, based on serviceId match (association formed).
- a was associated with the AvailabilitySlot, based on slotId match, and with the ClinicProfessional and ClinicLocation of that slot (association formed).
- a was associated with the given Referral, based on referralId match (association formed).
- a was associated with every Resource required by the MedicalService (association formed).
- The status of the AvailabilitySlot was set to booked (attribute modification).
- The closed attribute of a WaitingListRound of the AvailabilitySlot that was not closed became true (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- ar was associated with the Patient of the Consultation (association formed).

### Contract CO9: joinWaitingList

**Operation:** joinWaitingList (patientId: String, serviceId: String, professionalId: String, specialtyName: String, fromDate: Date, toDate: Date, referralId: String)

**Cross References:** Use Cases: UC4 Add Patient to Waiting List.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A Patient with patientId exists.
- A MedicalService with serviceId exists.
- At least one preference is given: a ClinicProfessional, a Specialty, or a date range.
- A given date range has both fromDate and toDate, and fromDate is not after toDate.
- A given ClinicProfessional has the given Specialty.
- A given Referral is active, its Patient is the Patient, and its requestedProfessional or requestedSpecialty agrees with the given ClinicProfessional and Specialty.
- No AvailabilitySlot that the Patient could book for the MedicalService matches the given preferences.

**Postconditions:**

- A WaitingListEntry instance w was created (instance creation).
- w.requestDate was set to the current date (attribute modification).
- w.preferredStartDate was set to fromDate and w.preferredEndDate was set to toDate (attribute modification).
- w.status was set to waiting (attribute modification).
- w.priorityRank was set to the initial rank (attribute modification).
- w was associated with the WaitingList of the ClinicLocation (association formed).
- w was associated with the Patient, based on patientId match (association formed).
- w was associated with the MedicalService, based on serviceId match (association formed).
- w was associated with the given ClinicProfessional, based on professionalId match (association formed).
- w was associated with the given Specialty, based on specialtyName match (association formed).
- w was associated with the given Referral, based on referralId match (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO10: changeWaitingListPriority

**Operation:** changeWaitingListPriority (entryId: String, priorityRank: Integer)

**Cross References:** Use Cases: UC5 Manage Waiting List.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A WaitingListEntry with entryId exists and its status is waiting.
- priorityRank is a positive integer.

**Postconditions:**

- w.priorityRank was set to priorityRank, where w is the WaitingListEntry with entryId (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO11: removeWaitingListEntry

**Operation:** removeWaitingListEntry (entryId: String)

**Cross References:** Use Cases: UC5 Manage Waiting List.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A WaitingListEntry with entryId exists and its status is waiting.

**Postconditions:**

- w.status was set to removed, where w is the WaitingListEntry with entryId (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO12: cancelAppointment

**Operation:** cancelAppointment (appointmentId: String)

**Cross References:** Use Cases: UC6 Cancel Appointment.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- An Appointment with appointmentId exists.
- The status of the Appointment is neither cancelled nor completed.

**Postconditions:**

- a.status was set to cancelled, where a is the Appointment with appointmentId (attribute modification).
- The associations between a and its allocated Resources were broken (association broken).
- The status of the AvailabilitySlot of a was set to available (attribute modification).
- A WaitingListRound instance r was created (instance creation).
- r.closed was set to false (attribute modification).
- r was associated with a and with the AvailabilitySlot of a (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO13: contactWaitingList

**Operation:** contactWaitingList (action: WaitingListContactOutcome, entryId: String, slotId: String)

**Cross References:** Use Cases: UC7 Offer Available Appointment.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- action is offered, declined or accepted.
- An AvailabilitySlot with slotId exists, its status is available and it has a WaitingListRound whose closed attribute is false.
- A WaitingListEntry with entryId exists, its status is waiting, and its MedicalService and preferences match the AvailabilitySlot.
- For the action offered, the WaitingListEntry has the highest priorityRank among the matching entries that have no WaitingListContact in the WaitingListRound.
- For the action declined or accepted, the WaitingListEntry has a WaitingListContact with outcome offered in the WaitingListRound.
- For the action accepted, the preconditions of requestAppointment hold for the Patient and MedicalService of the WaitingListEntry and the AvailabilitySlot.

**Postconditions:**

- For the action offered, a WaitingListContact instance c was created (instance creation).
- c associated the WaitingListRound r of the AvailabilitySlot, based on slotId match, with the WaitingListEntry w, based on entryId match (association formed).
- c.outcome was set to offered (attribute modification).
- For the action declined, c.outcome was set to declined, where c is the WaitingListContact between r and w (attribute modification).
- For the action accepted, c.outcome was set to accepted, where c is the WaitingListContact between r and w (attribute modification).
- For the action accepted, an Appointment instance a was created (instance creation).
- a.date, a.startTime and a.endTime were set from the date and startTime of the AvailabilitySlot and the durationMinutes of the MedicalService of w (attribute modification).
- a.status was set to requested (attribute modification).
- a.channel was set to PHONE (attribute modification).
- a.requestedBy was set to staff (attribute modification).
- a was associated with the Patient and the MedicalService of w (association formed).
- a was associated with the AvailabilitySlot and with the ClinicProfessional and ClinicLocation of that slot (association formed).
- a was associated with the Referral of w (association formed).
- a was associated with every Resource required by the MedicalService (association formed).
- a was associated with w (association formed).
- The status of the AvailabilitySlot was set to booked (attribute modification).
- w.status was set to accepted (attribute modification).
- r.closed became true (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO14: makeAvailability

**Operation:** makeAvailability (professionalId: String, fromDate: Date, toDate: Date, recurrence: Recurrence, weekdays: DayOfWeek, dayOfMonth: Integer, startTime: Time, endTime: Time, slotMinutes: Integer)

**Cross References:** Use Cases: UC8 Make Availability.

**Preconditions:**

- A ClinicProfessional with professionalId exists.
- fromDate is not after toDate.
- startTime is before endTime.
- slotMinutes is positive and divides the time between startTime and endTime exactly.
- recurrence is weekly or monthly. A weekly recurrence has at least one DayOfWeek in weekdays, and a monthly recurrence has a dayOfMonth from 1 to 31.
- The ClinicProfessional has no AvailabilitySlot that overlaps the new availability.

**Postconditions:**

- A Schedule instance s was created (instance creation).
- s.effectiveFrom was set to fromDate and s.effectiveTo was set to toDate (attribute modification).
- s.recurrence was set to recurrence and s.dayOfMonth to dayOfMonth (attribute modification).
- s.startTime was set to startTime, s.endTime to endTime and s.slotMinutes to slotMinutes (attribute modification).
- s was associated with the ClinicProfessional, based on professionalId match, and with the ClinicLocation (association formed).
- A ScheduleDay instance was created for each DayOfWeek in weekdays (instance creation).
- The dayOfWeek of each new ScheduleDay was set to its DayOfWeek (attribute modification).
- Each new ScheduleDay was associated with s (association formed).
- An AvailabilitySlot instance was created for each interval of slotMinutes between startTime and endTime on each date from fromDate to toDate that matches the recurrence (instance creation).
- The date, startTime and endTime of each new AvailabilitySlot were set to its interval, and its status was set to available (attribute modification).
- Each new AvailabilitySlot was associated with s, with the ClinicProfessional and with the ClinicLocation (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO15: importAvailability

**Operation:** importAvailability (sourcePath: String)

**Cross References:** Use Cases: UC9 Import Availability.

**Preconditions:**

- The file at sourcePath is readable and every row gives a firstName, lastName, title, Specialty name, date, startTime and endTime.
- In every row the startTime is before the endTime.
- No row overlaps another row or an existing AvailabilitySlot of the same ClinicProfessional.

**Postconditions:**

- A ClinicProfessional instance was created for each row that matched no existing ClinicProfessional by firstName, lastName, title and Specialty (instance creation).
- The firstName, lastName and title of each new ClinicProfessional were set from its row (attribute modification).
- Each new ClinicProfessional was associated with the Specialty named in its row and with the ClinicLocation (association formed).
- An AvailabilitySlot instance was created for each row (instance creation).
- The date, startTime and endTime of each new AvailabilitySlot were set from its row, and its status was set to available (attribute modification).
- Each new AvailabilitySlot was associated with the ClinicProfessional of its row and with the ClinicLocation (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO16: exportAvailability

**Operation:** exportAvailability (destinationPath: String)

**Cross References:** Use Cases: UC10 Export Availability.

**Preconditions:**

- A file can be written at destinationPath.

**Postconditions:**

- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- No other instance was created or deleted, no other association was formed or broken, and no attribute was modified.

### Contract CO17: confirmAppointment

**Operation:** confirmAppointment (appointmentId: String)

**Cross References:** Use Cases: UC16 Confirm Appointment.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- An Appointment with appointmentId exists.
- The status of the Appointment is requested or rescheduled.
- The status of the AvailabilitySlot of the Appointment is not blocked.

**Postconditions:**

- a.status was set to confirmed, where a is the Appointment with appointmentId (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO18: rescheduleAppointment

**Operation:** rescheduleAppointment (appointmentId: String, slotId: String)

**Cross References:** Use Cases: UC17 Reschedule Appointment.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- An Appointment with appointmentId exists.
- The status of the Appointment is neither cancelled nor completed, and it has no arrivalTime.
- An AvailabilitySlot with slotId exists, its status is available and it starts in the future.
- The durationMinutes of the MedicalService of the Appointment fits within the AvailabilitySlot.
- Neither the Patient nor the ClinicProfessional offering the AvailabilitySlot has another Appointment that is not cancelled and overlaps the new time.
- Every Resource required by the MedicalService has status available and is not allocated to another Appointment that is not cancelled and overlaps the new time.
- The Referral of the Appointment is active, and its requestedProfessional is the ClinicProfessional offering the AvailabilitySlot or its requestedSpecialty is that professional's Specialty.

**Postconditions:**

- The association between the Appointment a, based on appointmentId match, and its previous AvailabilitySlot and ClinicProfessional was broken (association broken).
- The status of the previous AvailabilitySlot was set to available (attribute modification).
- a was associated with the AvailabilitySlot, based on slotId match, and with the ClinicProfessional and ClinicLocation of that slot (association formed).
- a.date, a.startTime and a.endTime were set from the date and startTime of the AvailabilitySlot and the durationMinutes of the MedicalService (attribute modification).
- a.status was set to rescheduled (attribute modification).
- The associations between a and its previously allocated Resources were broken (association broken).
- a was associated with every Resource required by the MedicalService (association formed).
- The status of the AvailabilitySlot was set to booked (attribute modification).
- The closed attribute of a WaitingListRound of the AvailabilitySlot that was not closed became true (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO19: registerPatient

**Operation:** registerPatient (firstName: String, lastName: String, dateOfBirth: Date, phone: String, healthInsuranceNumber: String, coverageType: CoverageType)

**Cross References:** Use Cases: UC18 Manage Patient Registration.

**Preconditions:**

- firstName, lastName and phone are given.
- dateOfBirth is not in the future.
- No Patient has the given healthInsuranceNumber.

**Postconditions:**

- A Patient instance p was created (instance creation).
- p.firstName was set to firstName and p.lastName was set to lastName (attribute modification).
- p.dateOfBirth was set to dateOfBirth (attribute modification).
- p.phoneNumber was set to phone (attribute modification).
- p.healthInsuranceNumber was set to healthInsuranceNumber (attribute modification).
- p.coverageType was set to coverageType (attribute modification).
- A ClinicalRecord instance cr was created (instance creation).
- cr.creationDate was set to the current date (attribute modification).
- cr was associated with p (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO20: updatePatient

**Operation:** updatePatient (patientId: String, firstName: String, lastName: String, dateOfBirth: Date, phone: String, healthInsuranceNumber: String, coverageType: CoverageType)

**Cross References:** Use Cases: UC18 Manage Patient Registration.

**Preconditions:**

- A Patient with patientId exists.
- firstName, lastName and phone are given.
- dateOfBirth is not in the future.
- No other Patient has the given healthInsuranceNumber.

**Postconditions:**

- p.firstName was set to firstName and p.lastName was set to lastName, where p is the Patient with patientId (attribute modification).
- p.dateOfBirth was set to dateOfBirth (attribute modification).
- p.phoneNumber was set to phone (attribute modification).
- p.healthInsuranceNumber was set to healthInsuranceNumber (attribute modification).
- p.coverageType was set to coverageType (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO21: registerProfessional

**Operation:** registerProfessional (firstName: String, lastName: String, title: String, specialtyName: String, licenseNumber: String, professionalType: ProfessionalType)

**Cross References:** Use Cases: UC19 Manage Healthcare Professional Profile.

**Preconditions:**

- firstName, lastName, title, specialtyName and licenseNumber are given.
- No HealthcareProfessional has the given licenseNumber.

**Postconditions:**

- A ClinicProfessional instance cp was created (instance creation).
- cp.firstName was set to firstName and cp.lastName was set to lastName (attribute modification).
- cp.title was set to title (attribute modification).
- cp.licenseNumber was set to licenseNumber (attribute modification).
- cp.professionalType was set to professionalType (attribute modification).
- A Specialty instance with its name set to specialtyName was created where none existed (instance creation, attribute modification).
- cp was associated with the Specialty, based on specialtyName match (association formed).
- cp was associated with the ClinicLocation (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO22: registerExternalProfessional

**Operation:** registerExternalProfessional (firstName: String, lastName: String, licenseNumber: String, professionalType: ProfessionalType)

**Cross References:** Use Cases: UC19 Manage Healthcare Professional Profile.

**Preconditions:**

- firstName, lastName and licenseNumber are given.
- No HealthcareProfessional has the given licenseNumber.

**Postconditions:**

- An ExternalProfessional instance ep was created (instance creation).
- ep.firstName was set to firstName and ep.lastName was set to lastName (attribute modification).
- ep.licenseNumber was set to licenseNumber (attribute modification).
- ep.professionalType was set to professionalType (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO23: updateProfessional

**Operation:** updateProfessional (professionalId: String, firstName: String, lastName: String, title: String, specialtyName: String, licenseNumber: String, professionalType: ProfessionalType)

**Cross References:** Use Cases: UC19 Manage Healthcare Professional Profile.

**Preconditions:**

- A ClinicProfessional with professionalId exists.
- firstName, lastName, title, specialtyName and licenseNumber are given.
- No other HealthcareProfessional has the given licenseNumber.

**Postconditions:**

- cp.firstName was set to firstName and cp.lastName was set to lastName, where cp is the ClinicProfessional with professionalId (attribute modification).
- cp.title was set to title (attribute modification).
- cp.licenseNumber was set to licenseNumber (attribute modification).
- cp.professionalType was set to professionalType (attribute modification).
- A Specialty instance with its name set to specialtyName was created where none existed (instance creation, attribute modification).
- The association between cp and its previous Specialty was broken (association broken).
- cp was associated with the Specialty, based on specialtyName match (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO24: viewOfferings

**Operation:** viewOfferings (professionalId: String, fromDate: Date, toDate: Date)

**Cross References:** Use Cases: UC13 Manage Professional Availability.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A ClinicProfessional with professionalId exists.
- fromDate is not after toDate.

**Postconditions:**

- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- No other instance was created or deleted, no other association was formed or broken, and no attribute was modified.

### Contract CO25: manageResource

**Operation:** manageResource (resourceId: String, type: String, name: String, status: ResourceStatus, roleType: StaffRoleType)

**Cross References:** Use Cases: UC20 Manage Resources.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- type names a kind of Resource: ExaminationRoom, MedicalEquipment or AssistingStaffRole.
- name is given.
- roleType is given for an AssistingStaffRole and for no other kind of Resource.
- A given resourceId identifies a Resource.
- A Resource allocated to an Appointment that is neither cancelled nor completed and has not ended keeps its kind and roleType, and its status stays available.

**Postconditions:**

- A Resource instance r of the kind named by type was created where no resourceId was given (instance creation).
- A new r was associated with the ClinicLocation (association formed).
- r.name was set to name, where r is the new Resource or the Resource with resourceId (attribute modification).
- r.status was set to status (attribute modification).
- r.roleType was set to roleType where r is an AssistingStaffRole (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO26: requireResource

**Operation:** requireResource (serviceId: String, resourceId: String, quantity: Integer)

**Cross References:** Use Cases: UC20 Manage Resources.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- A MedicalService with serviceId exists.
- A Resource with resourceId exists.
- quantity is 0 or 1.

**Postconditions:**

- For quantity 1, the MedicalService, based on serviceId match, was associated with the Resource, based on resourceId match, where it was not already, and a ResourceRequirement instance rr was created for that association (association formed, instance creation).
- rr.quantityRequired was set to 1 (attribute modification).
- For quantity 0, the association between the MedicalService and the Resource was broken and its ResourceRequirement instance was deleted (association broken, instance deletion).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO27: issueReferral

**Operation:** issueReferral (patientId: String, targetKind: String, target: String, clinicalReason: String, priority: Integer)

**Cross References:** Use Cases: UC12 Issue Referral.

**Preconditions:**

- The actor is a registered HealthcareProfessional.
- A Patient with patientId exists.
- targetKind is specialty or professional.
- target names a Specialty or identifies a ClinicProfessional, as targetKind states.
- clinicalReason is given.
- A given priority is a positive integer.

**Postconditions:**

- A Referral instance r was created (instance creation).
- r.issueDate was set to the current date (attribute modification).
- r.clinicalReason was set to clinicalReason (attribute modification).
- r.priority was set to priority (attribute modification).
- r.active was set to true (attribute modification).
- r was associated with the Patient, based on patientId match (association formed).
- r was associated with the HealthcareProfessional who issued it as referringProfessional (association formed).
- r was associated with the Specialty given by target as requestedSpecialty, or with the ClinicProfessional given by target as requestedProfessional (association formed).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO28: updateReferralStatus

**Operation:** updateReferralStatus (referralId: String, active: Boolean)

**Cross References:** Use Cases: UC22 Update Referral Status.

**Preconditions:**

- A Referral with referralId exists.
- The actor is the HealthcareProfessional who issued the Referral.

**Postconditions:**

- r.active was set to active, where r is the Referral with referralId (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).

### Contract CO29: exportAppointmentsToICal

**Operation:** exportAppointmentsToICal (selector: String, fromDate: Date, destinationPath: String)

**Cross References:** Use Cases: UC14 Export Appointments to iCalendar.

**Preconditions:**

- The actor is an AdministrativeStaff member.
- selector identifies one ClinicProfessional, one Patient, or one kind of Referral target.
- A file can be written at destinationPath.

**Postconditions:**

- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
- No other instance was created or deleted, no other association was formed or broken, and no attribute was modified.

### Contract CO30: registerService

**Operation:** registerService (name: String, durationMinutes: Integer, requiresReferral: Boolean)

**Cross References:** Use Cases: UC23 Register Medical Service.

**Preconditions:**

- name is given and no MedicalService has that name.
- durationMinutes is positive.

**Postconditions:**

- A MedicalService instance ms was created (instance creation).
- ms.name was set to name (attribute modification).
- ms.durationMinutes was set to durationMinutes (attribute modification).
- ms.requiresReferral was set to requiresReferral (attribute modification).
- An AuditRecord instance ar was created (instance creation).
- ar was associated with the acting Person (association formed).
