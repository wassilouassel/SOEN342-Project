package clinic;

import clinic.Domain.*;
import java.time.LocalDateTime;
import java.util.*;

/** Demo metadata only, held in memory. Called only while the façade monitor is held. */
final class AuditLog {
    private final List<AuditEntry> entries = new ArrayList<>();

    void record(Session session, String patientId, String appointmentId, String operation, String failureCode,
                LocalDateTime occurredAt) {
        AuditOutcome outcome = failureCode == null ? AuditOutcome.SUCCESS : AuditOutcome.REJECTED;
        entries.add(new AuditEntry(occurredAt, session == null ? null : session.actorId(), patientId, appointmentId,
                operation, outcome, failureCode));
    }

    List<AuditEntry> entries() { return List.copyOf(entries); }
}
