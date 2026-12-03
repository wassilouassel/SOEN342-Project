package clinic;

import java.time.Clock;
import java.time.LocalDateTime;

/** Writes action metadata only, using the caller's transaction and the clinic-local clock. */
final class AuditLog {
    private final Db db;
    private final Clock clock;

    AuditLog(Db db, Clock clock) {
        this.db = db;
        this.clock = clock.withZone(ClinicSystem.CLINIC_ZONE);
    }

    void reject(String actor, String operation, String failureCode, String patientId, String appointmentId) {
        var appointments = db.rows("SELECT patientID FROM Appointments WHERE appointmentID = ?", appointmentId);
        // A resolved appointment's owner is authoritative; a submitted patient identity
        // (for example, a patient acting on someone else's appointment) is only the actor.
        if (appointments.isEmpty()) appointmentId = null;
        else patientId = appointments.get(0).text("patientID");
        if (db.rows("SELECT 1 FROM Patients WHERE patientID = ?", patientId).isEmpty()) patientId = null;
        record(actor, operation, "REJECTED", failureCode, patientId, appointmentId);
    }

    void record(String actor, String operation, String outcome, String failureCode,
                String patientId, String appointmentId) {
        try {
            // Like every other stored timestamp, occurredAt is clinic-local without an offset.
            db.exec("""
                    INSERT INTO AuditRecords (occurredAt, actorID, operation, outcome, failureCode, patientID, appointmentID)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, Db.dateTime(LocalDateTime.now(clock)), actor, operation, outcome, failureCode, patientId, appointmentId);
        } catch (RuntimeException e) {
            throw new ClinicException("auditUnavailable", "Could not retain required audit metadata");
        }
    }
}
