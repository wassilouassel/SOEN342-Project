-- Persist opaque event identity independently of internal IDs and export selectors.
CREATE TABLE IF NOT EXISTS CalendarEventUids (
    appointmentID TEXT NOT NULL PRIMARY KEY REFERENCES Appointments(appointmentID),
    uid TEXT NOT NULL UNIQUE
) STRICT;
