CREATE TABLE IF NOT EXISTS ClinicalRecords (
    patientID TEXT NOT NULL PRIMARY KEY REFERENCES Patients(patientID)
) STRICT;

INSERT OR IGNORE INTO ClinicalRecords (patientID) SELECT patientID FROM Patients;

CREATE TRIGGER IF NOT EXISTS CreateClinicalRecordAfterPatientRegistration
AFTER INSERT ON Patients
BEGIN
    INSERT INTO ClinicalRecords (patientID) VALUES (NEW.patientID);
END;

CREATE TABLE IF NOT EXISTS Consultations (
    consultationID TEXT NOT NULL PRIMARY KEY,
    appointmentID TEXT NOT NULL UNIQUE REFERENCES Appointments(appointmentID),
    patientID TEXT NOT NULL REFERENCES ClinicalRecords(patientID),
    observations TEXT,
    diagnoses TEXT,
    treatmentRecommendations TEXT,
    followUpRequirements TEXT,
    CHECK (coalesce(observations, diagnoses, treatmentRecommendations, followUpRequirements) IS NOT NULL)
) STRICT;

CREATE INDEX IF NOT EXISTS ConsultationsByPatient ON Consultations (patientID);

CREATE TABLE IF NOT EXISTS AppointmentArrivals (
    appointmentID TEXT NOT NULL PRIMARY KEY REFERENCES Appointments(appointmentID),
    staffActorID TEXT NOT NULL CHECK (length(trim(staffActorID)) > 0)
) STRICT;

CREATE TABLE IF NOT EXISTS AppointmentFollowUps (
    appointmentID TEXT NOT NULL PRIMARY KEY REFERENCES Appointments(appointmentID),
    consultationID TEXT NOT NULL REFERENCES Consultations(consultationID)
) STRICT;

CREATE TABLE IF NOT EXISTS AuditRecords (
    auditID INTEGER PRIMARY KEY,
    -- The application supplies clinic-local time; the default (UTC) applies only to manual inserts.
    occurredAt TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%S', 'now')),
    actorID TEXT,
    patientID TEXT REFERENCES Patients(patientID),
    appointmentID TEXT REFERENCES Appointments(appointmentID),
    operation TEXT NOT NULL,
    outcome TEXT NOT NULL CHECK (outcome IN ('SUCCESS', 'REJECTED')),
    failureCode TEXT,
    CHECK ((outcome = 'SUCCESS' AND failureCode IS NULL)
        OR (outcome = 'REJECTED' AND failureCode IS NOT NULL))
) STRICT;
