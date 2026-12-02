-- Iteration 3 system data model. Run once on an empty SQLite database (3.37+).
-- This PRAGMA must also be set on every connection that opens the database later.
PRAGMA foreign_keys = ON;
BEGIN;

CREATE TABLE Specialties (
    specialtyID TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL UNIQUE
) STRICT;

CREATE TABLE HealthcareProfessionals (
    professionalID TEXT NOT NULL PRIMARY KEY,
    discriminatorType TEXT NOT NULL CHECK (discriminatorType IN ('CLINIC', 'EXTERNAL')),
    firstName TEXT NOT NULL,
    lastName TEXT NOT NULL,
    licenseNumber TEXT NOT NULL UNIQUE,
    professionalType TEXT NOT NULL CHECK (professionalType IN (
        'family_physician', 'specialist_physician', 'nurse', 'other'
    )),
    title TEXT,
    specialtyID TEXT REFERENCES Specialties(specialtyID),
    CHECK (discriminatorType = 'EXTERNAL' OR title IS NOT NULL)
) STRICT;

CREATE TABLE Patients (
    patientID TEXT NOT NULL PRIMARY KEY,
    firstName TEXT NOT NULL,
    lastName TEXT NOT NULL,
    dateOfBirth TEXT NOT NULL CHECK (date(dateOfBirth, '+0 days') IS dateOfBirth),
    phoneNumber TEXT NOT NULL,
    -- The ERD shows UNIQUE but no nullability; NULL represents no insurance number.
    insuranceNumber TEXT UNIQUE,
    coverageType TEXT NOT NULL CHECK (coverageType IN ('RAMQ', 'private'))
) STRICT;

CREATE TABLE MedicalServices (
    serviceID TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL UNIQUE,
    durationMinutes INTEGER NOT NULL CHECK (durationMinutes > 0),
    requiresReferral INTEGER NOT NULL CHECK (requiresReferral IN (0, 1))
) STRICT;

CREATE TABLE Schedules (
    scheduleID TEXT NOT NULL PRIMARY KEY,
    professionalID TEXT NOT NULL REFERENCES HealthcareProfessionals(professionalID),
    validFrom TEXT NOT NULL CHECK (date(validFrom, '+0 days') IS validFrom),
    validTo TEXT NOT NULL CHECK (date(validTo, '+0 days') IS validTo),
    recurrence TEXT NOT NULL CHECK (recurrence IN ('WEEKLY', 'BIWEEKLY', 'MONTHLY', 'NONE')),
    weekdays TEXT NOT NULL,
    dayOfMonth INTEGER CHECK (dayOfMonth BETWEEN 1 AND 31),
    startTime TEXT NOT NULL CHECK (time(startTime, '+0 seconds') IS startTime),
    endTime TEXT NOT NULL CHECK (time(endTime, '+0 seconds') IS endTime),
    slotMinutes INTEGER NOT NULL CHECK (slotMinutes > 0),
    CHECK (validFrom <= validTo),
    CHECK (startTime < endTime)
) STRICT;

CREATE TABLE AvailabilitySlots (
    slotID TEXT NOT NULL PRIMARY KEY,
    professionalID TEXT NOT NULL REFERENCES HealthcareProfessionals(professionalID),
    scheduleID TEXT REFERENCES Schedules(scheduleID),
    slotDate TEXT NOT NULL CHECK (date(slotDate, '+0 days') IS slotDate),
    startTime TEXT NOT NULL CHECK (time(startTime, '+0 seconds') IS startTime),
    endTime TEXT NOT NULL CHECK (time(endTime, '+0 seconds') IS endTime),
    status TEXT NOT NULL CHECK (status IN ('available', 'booked', 'blocked')),
    CHECK (startTime < endTime)
) STRICT;

CREATE TABLE Referrals (
    referralID TEXT NOT NULL PRIMARY KEY,
    patientID TEXT NOT NULL REFERENCES Patients(patientID),
    referringProfessionalID TEXT NOT NULL REFERENCES HealthcareProfessionals(professionalID),
    requestedProfessionalID TEXT REFERENCES HealthcareProfessionals(professionalID),
    requestedSpecialtyID TEXT REFERENCES Specialties(specialtyID),
    issueDate TEXT NOT NULL CHECK (date(issueDate, '+0 days') IS issueDate),
    clinicalReason TEXT NOT NULL,
    active INTEGER NOT NULL CHECK (active IN (0, 1)),
    referralType TEXT GENERATED ALWAYS AS (
        CASE WHEN requestedSpecialtyID IS NOT NULL THEN 'SPECIALTY' ELSE 'PROFESSIONAL' END
    ) VIRTUAL NOT NULL,
    CONSTRAINT ReferralHasReferringProfessional CHECK (length(trim(referringProfessionalID)) > 0),
    CONSTRAINT ReferralHasRequestedTarget CHECK (
        (requestedSpecialtyID IS NOT NULL AND length(trim(requestedSpecialtyID)) > 0
            AND requestedProfessionalID IS NULL)
        OR (requestedProfessionalID IS NOT NULL AND length(trim(requestedProfessionalID)) > 0
            AND requestedSpecialtyID IS NULL)
    )
) STRICT;

CREATE TABLE Resources (
    resourceID TEXT NOT NULL PRIMARY KEY,
    resourceType TEXT NOT NULL CHECK (resourceType IN ('EQUIPMENT', 'ROOM', 'STAFF_ROLE')),
    name TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('available', 'in_use', 'maintenance')),
    roleType TEXT CHECK (roleType IN ('nurse', 'medical_assistant')),
    CHECK (resourceType <> 'STAFF_ROLE' OR roleType IS NOT NULL)
) STRICT;

CREATE TABLE WaitingListEntries (
    entryID TEXT NOT NULL PRIMARY KEY,
    patientID TEXT NOT NULL REFERENCES Patients(patientID),
    serviceID TEXT NOT NULL REFERENCES MedicalServices(serviceID),
    targetSpecialtyID TEXT REFERENCES Specialties(specialtyID),
    offeredSlotID TEXT REFERENCES AvailabilitySlots(slotID),
    status TEXT NOT NULL CHECK (status IN ('waiting', 'offered', 'accepted', 'declined', 'removed')),
    createdAt TEXT NOT NULL CHECK (strftime('%Y-%m-%dT%H:%M:%S', createdAt, '+0 seconds') IS createdAt)
) STRICT;

CREATE TABLE Appointments (
    appointmentID TEXT NOT NULL PRIMARY KEY,
    patientID TEXT NOT NULL REFERENCES Patients(patientID),
    serviceID TEXT NOT NULL REFERENCES MedicalServices(serviceID),
    professionalID TEXT NOT NULL REFERENCES HealthcareProfessionals(professionalID),
    slotID TEXT NOT NULL REFERENCES AvailabilitySlots(slotID),
    referralID TEXT REFERENCES Referrals(referralID),
    location TEXT NOT NULL,
    dateTime TEXT NOT NULL CHECK (strftime('%Y-%m-%dT%H:%M:%S', dateTime, '+0 seconds') IS dateTime),
    arrivalTime TEXT CHECK (strftime('%Y-%m-%dT%H:%M:%S', arrivalTime, '+0 seconds') IS arrivalTime),
    endTime TEXT NOT NULL CHECK (strftime('%Y-%m-%dT%H:%M:%S', endTime, '+0 seconds') IS endTime),
    status TEXT NOT NULL CHECK (status IN ('requested', 'confirmed', 'rescheduled', 'cancelled', 'completed')),
    requestedBy TEXT NOT NULL,
    channel TEXT NOT NULL CHECK (channel IN ('CLINIC', 'PHONE')),
    notes TEXT,
    CONSTRAINT ValidAppointmentTimeRange CHECK (dateTime < endTime)
) STRICT;

CREATE TABLE ServiceResourceRequirements (
    serviceID TEXT NOT NULL REFERENCES MedicalServices(serviceID),
    resourceID TEXT NOT NULL REFERENCES Resources(resourceID),
    quantityRequired INTEGER NOT NULL CHECK (quantityRequired > 0),
    PRIMARY KEY (serviceID, resourceID)
) STRICT;

CREATE TABLE AppointmentResources (
    appointmentID TEXT NOT NULL REFERENCES Appointments(appointmentID),
    resourceID TEXT NOT NULL REFERENCES Resources(resourceID),
    PRIMARY KEY (appointmentID, resourceID)
) STRICT;

CREATE INDEX BookedAppointmentsByProfessional
ON Appointments (professionalID, dateTime, endTime) WHERE status <> 'cancelled';
CREATE INDEX AppointmentsBySlot ON Appointments (slotID);
CREATE INDEX AppointmentResourcesByResource ON AppointmentResources (resourceID, appointmentID);

-- AFTER checks see the new row (also on INSERT OR REPLACE). ABORT reverts the
-- whole SQL statement; the caller rolls back any earlier steps of its transaction.
CREATE TRIGGER CheckAppointmentInsert AFTER INSERT ON Appointments
BEGIN
    SELECT RAISE(ABORT, 'BookedAppointmentWithinProfessionalSchedule')
    WHERE NEW.status IN ('requested', 'confirmed', 'rescheduled') AND NOT EXISTS (
        SELECT 1 FROM AvailabilitySlots AS slot
        WHERE slot.slotID = NEW.slotID AND slot.professionalID = NEW.professionalID
          AND slot.status <> 'blocked'
          AND NEW.dateTime >= slot.slotDate || 'T' || slot.startTime
          AND NEW.endTime <= slot.slotDate || 'T' || slot.endTime
    );
    SELECT RAISE(ABORT, 'NoProfessionalDoubleBooking')
    WHERE NEW.status <> 'cancelled' AND EXISTS (
        SELECT 1 FROM Appointments AS other
        WHERE other.professionalID = NEW.professionalID AND other.status <> 'cancelled'
          AND other.appointmentID <> NEW.appointmentID
          AND other.dateTime < NEW.endTime AND NEW.dateTime < other.endTime
    );
    SELECT RAISE(ABORT, 'NoResourceDoubleBooking')
    WHERE NEW.status <> 'cancelled' AND EXISTS (
        SELECT 1 FROM AppointmentResources AS assigned
        JOIN AppointmentResources AS shared ON shared.resourceID = assigned.resourceID
        JOIN Appointments AS other ON other.appointmentID = shared.appointmentID
        WHERE assigned.appointmentID = NEW.appointmentID AND other.appointmentID <> NEW.appointmentID
          AND other.status <> 'cancelled'
          AND other.dateTime < NEW.endTime AND NEW.dateTime < other.endTime
    );
END;

CREATE TRIGGER CheckAppointmentUpdate
AFTER UPDATE OF appointmentID, professionalID, slotID, dateTime, endTime, status ON Appointments
BEGIN
    SELECT RAISE(ABORT, 'BookedAppointmentWithinProfessionalSchedule')
    WHERE NEW.status IN ('requested', 'confirmed', 'rescheduled') AND NOT EXISTS (
        SELECT 1 FROM AvailabilitySlots AS slot
        WHERE slot.slotID = NEW.slotID AND slot.professionalID = NEW.professionalID
          AND slot.status <> 'blocked'
          AND NEW.dateTime >= slot.slotDate || 'T' || slot.startTime
          AND NEW.endTime <= slot.slotDate || 'T' || slot.endTime
    );
    SELECT RAISE(ABORT, 'NoProfessionalDoubleBooking')
    WHERE NEW.status <> 'cancelled' AND EXISTS (
        SELECT 1 FROM Appointments AS other
        WHERE other.professionalID = NEW.professionalID AND other.status <> 'cancelled'
          AND other.appointmentID <> NEW.appointmentID
          AND other.dateTime < NEW.endTime AND NEW.dateTime < other.endTime
    );
    SELECT RAISE(ABORT, 'NoResourceDoubleBooking')
    WHERE NEW.status <> 'cancelled' AND EXISTS (
        SELECT 1 FROM AppointmentResources AS assigned
        JOIN AppointmentResources AS shared ON shared.resourceID = assigned.resourceID
        JOIN Appointments AS other ON other.appointmentID = shared.appointmentID
        WHERE assigned.appointmentID = NEW.appointmentID AND other.appointmentID <> NEW.appointmentID
          AND other.status <> 'cancelled'
          AND other.dateTime < NEW.endTime AND NEW.dateTime < other.endTime
    );
END;

-- A slot edit or replacement must not invalidate a booked appointment.
CREATE TRIGGER CheckAvailabilitySlotInsert AFTER INSERT ON AvailabilitySlots
BEGIN
    SELECT RAISE(ABORT, 'BookedAppointmentWithinProfessionalSchedule')
    WHERE EXISTS (
        SELECT 1 FROM Appointments AS appointment
        WHERE appointment.slotID = NEW.slotID
          AND appointment.status IN ('requested', 'confirmed', 'rescheduled')
          AND (NEW.status = 'blocked' OR appointment.professionalID <> NEW.professionalID
               OR appointment.dateTime < NEW.slotDate || 'T' || NEW.startTime
               OR appointment.endTime > NEW.slotDate || 'T' || NEW.endTime)
    );
END;

CREATE TRIGGER CheckAvailabilitySlotUpdate
AFTER UPDATE OF slotID, professionalID, slotDate, startTime, endTime, status ON AvailabilitySlots
BEGIN
    SELECT RAISE(ABORT, 'BookedAppointmentWithinProfessionalSchedule')
    WHERE EXISTS (
        SELECT 1 FROM Appointments AS appointment
        WHERE appointment.slotID = NEW.slotID
          AND appointment.status IN ('requested', 'confirmed', 'rescheduled')
          AND (NEW.status = 'blocked' OR appointment.professionalID <> NEW.professionalID
               OR appointment.dateTime < NEW.slotDate || 'T' || NEW.startTime
               OR appointment.endTime > NEW.slotDate || 'T' || NEW.endTime)
    );
END;

CREATE TRIGGER CheckAppointmentResourceInsert AFTER INSERT ON AppointmentResources
BEGIN
    SELECT RAISE(ABORT, 'NoResourceDoubleBooking')
    WHERE EXISTS (
        SELECT 1 FROM Appointments AS appointment
        JOIN AppointmentResources AS shared ON shared.resourceID = NEW.resourceID
        JOIN Appointments AS other ON other.appointmentID = shared.appointmentID
        WHERE appointment.appointmentID = NEW.appointmentID
          AND other.appointmentID <> NEW.appointmentID
          AND appointment.status <> 'cancelled' AND other.status <> 'cancelled'
          AND other.dateTime < appointment.endTime AND appointment.dateTime < other.endTime
    );
END;

CREATE TRIGGER CheckAppointmentResourceUpdate AFTER UPDATE ON AppointmentResources
BEGIN
    SELECT RAISE(ABORT, 'NoResourceDoubleBooking')
    WHERE EXISTS (
        SELECT 1 FROM Appointments AS appointment
        JOIN AppointmentResources AS shared ON shared.resourceID = NEW.resourceID
        JOIN Appointments AS other ON other.appointmentID = shared.appointmentID
        WHERE appointment.appointmentID = NEW.appointmentID
          AND other.appointmentID <> NEW.appointmentID
          AND appointment.status <> 'cancelled' AND other.status <> 'cancelled'
          AND other.dateTime < appointment.endTime AND appointment.dateTime < other.endTime
    );
END;

COMMIT;
