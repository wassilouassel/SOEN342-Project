CREATE TABLE IF NOT EXISTS WaitingListPreferences (
    entryID TEXT NOT NULL PRIMARY KEY REFERENCES WaitingListEntries(entryID),
    professionalID TEXT REFERENCES HealthcareProfessionals(professionalID),
    fromDate TEXT,
    toDate TEXT,
    referralID TEXT REFERENCES Referrals(referralID),
    priorityRank INTEGER NOT NULL DEFAULT 100 CHECK (priorityRank > 0),
    CHECK ((fromDate IS NULL AND toDate IS NULL) OR
           (fromDate IS NOT NULL AND toDate IS NOT NULL AND fromDate <= toDate))
) STRICT;

-- A database initialized with schema.sql may already contain waiting-list entries.
-- Preserve their base status, target specialty, and offered slot; new preferences default to absent.
INSERT OR IGNORE INTO WaitingListPreferences (entryID) SELECT entryID FROM WaitingListEntries;

CREATE TABLE IF NOT EXISTS AppointmentWaitlistFills (
    appointmentID TEXT NOT NULL PRIMARY KEY REFERENCES Appointments(appointmentID),
    entryID TEXT NOT NULL UNIQUE REFERENCES WaitingListEntries(entryID)
) STRICT;

CREATE TABLE IF NOT EXISTS WaitingListRounds (
    roundID INTEGER PRIMARY KEY,
    cancelledAppointmentID TEXT NOT NULL UNIQUE REFERENCES Appointments(appointmentID),
    slotID TEXT NOT NULL REFERENCES AvailabilitySlots(slotID),
    closed INTEGER NOT NULL DEFAULT 0 CHECK (closed IN (0, 1))
) STRICT;

-- Contact history for one released opening, not a reservation.
CREATE TABLE IF NOT EXISTS WaitingListContacts (
    cancelledAppointmentID TEXT NOT NULL REFERENCES Appointments(appointmentID),
    entryID TEXT NOT NULL REFERENCES WaitingListEntries(entryID),
    outcome TEXT NOT NULL CHECK (outcome IN ('offered', 'declined', 'accepted')),
    PRIMARY KEY (cancelledAppointmentID, entryID)
) STRICT;

CREATE INDEX IF NOT EXISTS BookedAppointmentsByPatient
ON Appointments (patientID, dateTime, endTime) WHERE status <> 'cancelled';
