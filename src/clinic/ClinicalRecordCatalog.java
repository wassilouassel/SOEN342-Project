package clinic;

import clinic.Domain.*;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Clinical operations share the CLI command transaction with their required success audits. */
final class ClinicalRecordCatalog {
    record AppointmentMatch(String appointmentId, String serviceId, String professionalId,
                            String location, String dateTime, String status, String arrivalTime) {}
    record Arrival(String appointmentId, String arrivalTime, String status) {}
    record ConsultationReceipt(String consultationId, String appointmentId, String status) {}
    record ConsultationDetails(String consultationId, String appointmentId, String observations,
                               String diagnoses, String treatmentRecommendations,
                               String followUpRequirements, String additionalNotes) {}
    record RelatedReferral(String referralId, String referralType, String issuerId, String target,
                           String issueDate, boolean active, String clinicalReason, Integer priority) {}
    record RecordView(String patientId, List<ConsultationDetails> consultations, List<RelatedReferral> referrals) {}
    record FollowUp(String appointmentId, String status) {}

    private final Db db;
    private final Clock clock;
    private final AppointmentBook book;
    private final AuditLog audit;

    ClinicalRecordCatalog(Db db, Clock clock, AppointmentBook book) {
        this.db = db;
        this.clock = clock;
        this.book = book;
        this.audit = new AuditLog(db, clock);
    }

    List<AppointmentMatch> searchAppointment(Session session, String patientId, LocalDate date) {
        String actor = requireRole(session, Role.ADMINISTRATIVE_STAFF);
        if (date == null || date.getYear() < 1 || date.getYear() > 9999)
            throw new ClinicException("invalidInput", "Provide a valid appointment date");
        requirePatient(patientId);
        var matches = db.rows("""
                SELECT appointmentID, serviceID, professionalID, location, dateTime, status, arrivalTime
                FROM Appointments WHERE patientID = ? AND substr(dateTime, 1, 10) = ?
                ORDER BY dateTime, appointmentID
                """, patientId, date.toString()).stream().map(row -> new AppointmentMatch(
                row.text("appointmentID"), row.text("serviceID"), row.text("professionalID"),
                row.text("location"), row.text("dateTime"), row.text("status"), row.text("arrivalTime"))).toList();
        audit.record(actor, "searchAppointment", "SUCCESS", null, patientId, null);
        return matches;
    }

    Arrival registerArrival(Session session, String appointmentId) {
        Db.Row appointment = appointment(appointmentId);
        String actor = requireRole(session, Role.ADMINISTRATIVE_STAFF);
        if (!"confirmed".equals(appointment.text("status")))
            throw new ClinicException("invalidState", "Appointment is not confirmed");
        LocalDateTime now = LocalDateTime.now(clock);
        if (!LocalDateTime.parse(appointment.text("dateTime")).toLocalDate().equals(now.toLocalDate()))
            throw new ClinicException("wrongDate", "Appointment is not today in the clinic's time zone");
        String original = appointment.text("arrivalTime");
        if (original != null) throw new ClinicException("alreadyArrived", "Arrival already registered at " + original);
        String arrival = Db.dateTime(now);
        db.exec("UPDATE Appointments SET arrivalTime = ? WHERE appointmentID = ?", arrival, appointmentId);
        db.exec("INSERT INTO AppointmentArrivals (appointmentID, staffActorID) VALUES (?, ?)", appointmentId, actor);
        audit.record(actor, "registerArrival", "SUCCESS", null, appointment.text("patientID"), appointmentId);
        return new Arrival(appointmentId, arrival, "confirmed");
    }

    ConsultationReceipt recordConsultation(Session session, String appointmentId, String observations,
            String diagnoses, String treatmentRecommendations, String followUpRequirements, String additionalNotes) {
        String actor = requireProfessional(session);
        Db.Row appointment = appointment(appointmentId);
        requireAssignment(actor, appointment.text("professionalID"));
        if (!"confirmed".equals(appointment.text("status")) || appointment.text("arrivalTime") == null)
            throw new ClinicException("invalidState", "Appointment must be confirmed and arrived");
        if (!db.rows("SELECT 1 FROM Consultations WHERE appointmentID = ?", appointmentId).isEmpty())
            throw new ClinicException("invalidState", "Consultation already recorded");
        String patientId = appointment.text("patientID");
        requireRecord(patientId);
        observations = optional(observations);
        diagnoses = optional(diagnoses);
        treatmentRecommendations = optional(treatmentRecommendations);
        followUpRequirements = optional(followUpRequirements);
        if (observations == null && diagnoses == null && treatmentRecommendations == null && followUpRequirements == null)
            throw new ClinicException("invalidInput", "At least one clinical field is required");

        String id = db.nextId("Consultations", "consultationID", "C");
        db.exec("""
                INSERT INTO Consultations (consultationID, appointmentID, patientID, observations, diagnoses,
                                           treatmentRecommendations, followUpRequirements)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, appointmentId, patientId, observations, diagnoses, treatmentRecommendations, followUpRequirements);
        db.exec("UPDATE Appointments SET status = 'completed', notes = ? WHERE appointmentID = ?",
                optional(additionalNotes), appointmentId);
        audit.record(actor, "recordConsultation", "SUCCESS", null, patientId, appointmentId);
        return new ConsultationReceipt(id, appointmentId, "completed");
    }

    RecordView viewClinicalRecord(Session session, String patientId) {
        String actor = requireProfessional(session);
        requirePatient(patientId);
        requireRecord(patientId);
        // The demo has no independent care-team directory. An arrived or completed assignment establishes scope.
        if (db.rows("""
                SELECT 1 FROM Appointments WHERE patientID = ? AND professionalID = ?
                AND (status = 'completed' OR (status = 'confirmed' AND arrivalTime IS NOT NULL))
                LIMIT 1
                """, patientId, actor).isEmpty())
            throw new ClinicException("accessDenied", "Professional not in the patient's care scope");
        var consultations = db.rows("""
                SELECT c.consultationID, c.appointmentID, c.observations, c.diagnoses,
                       c.treatmentRecommendations, c.followUpRequirements, a.notes
                FROM Consultations c JOIN Appointments a ON a.appointmentID = c.appointmentID
                WHERE c.patientID = ? ORDER BY a.dateTime, c.consultationID
                """, patientId).stream().map(row -> new ConsultationDetails(row.text("consultationID"),
                row.text("appointmentID"), row.text("observations"), row.text("diagnoses"),
                row.text("treatmentRecommendations"), row.text("followUpRequirements"), row.text("notes"))).toList();
        var referrals = db.rows("""
                SELECT r.referralID, r.referralType, r.referringProfessionalID,
                       coalesce(r.requestedProfessionalID, s.name) AS target, r.issueDate, r.active, r.clinicalReason, p.priority
                FROM Referrals r LEFT JOIN Specialties s ON s.specialtyID = r.requestedSpecialtyID
                LEFT JOIN ReferralPriorities p ON p.referralID = r.referralID
                WHERE r.patientID = ? ORDER BY r.issueDate, r.referralID
                """, patientId).stream().map(row -> new RelatedReferral(row.text("referralID"), row.text("referralType"),
                row.text("referringProfessionalID"), row.text("target"), row.text("issueDate"),
                row.integer("active") == 1, row.text("clinicalReason"),
                row.text("priority") == null ? null : row.integer("priority"))).toList();
        audit.record(actor, "viewClinicalRecord", "SUCCESS", null, patientId, null);
        return new RecordView(patientId, consultations, referrals);
    }

    FollowUp requestFollowUp(Session session, String consultationId, String serviceId, String slotId, String referralId) {
        String actor = requireProfessional(session);
        var rows = db.rows("""
                SELECT c.patientID, a.professionalID FROM Consultations c
                JOIN Appointments a ON a.appointmentID = c.appointmentID WHERE c.consultationID = ?
                """, consultationId);
        if (rows.isEmpty()) throw new ClinicException("notFound", "Consultation not found");
        Db.Row consultation = rows.get(0);
        requireAssignment(actor, consultation.text("professionalID"));
        String patientId = consultation.text("patientID");
        var appointment = book.requestAppointment(patientId, serviceId, slotId, RequestChannel.CLINIC, optional(referralId));
        db.exec("INSERT INTO AppointmentFollowUps (appointmentID, consultationID) VALUES (?, ?)",
                appointment.id(), consultationId);
        audit.record(actor, "requestFollowUp", "SUCCESS", null, patientId, appointment.id());
        return new FollowUp(appointment.id(), "requested");
    }

    private Db.Row appointment(String id) {
        var rows = db.rows("""
                SELECT patientID, professionalID, dateTime, status, arrivalTime
                FROM Appointments WHERE appointmentID = ?
                """, id);
        if (rows.isEmpty()) throw new ClinicException("notFound", "Appointment not found");
        return rows.get(0);
    }

    private void requirePatient(String patientId) {
        if (db.rows("SELECT 1 FROM Patients WHERE patientID = ?", patientId).isEmpty())
            throw new ClinicException("notFound", "Patient not found");
    }

    private void requireRecord(String patientId) {
        if (db.rows("SELECT 1 FROM ClinicalRecords WHERE patientID = ?", patientId).isEmpty())
            throw new ClinicException("notFound", "Clinical record not found");
    }

    private static String requireRole(Session session, Role role) {
        if (session == null || session.role() != role || optional(session.actorId()) == null)
            throw new ClinicException("accessDenied", "An authorized simulated session is required");
        return session.actorId();
    }

    private String requireProfessional(Session session) {
        String actor = requireRole(session, Role.HEALTHCARE_PROFESSIONAL);
        if (db.rows("""
                SELECT 1 FROM HealthcareProfessionals WHERE professionalID = ? AND discriminatorType = 'CLINIC'
                """, actor).isEmpty()) throw new ClinicException("accessDenied", "A clinic professional is required");
        return actor;
    }

    private static void requireAssignment(String actor, String assigned) {
        if (!actor.equals(assigned)) throw new ClinicException("accessDenied", "Only the assigned professional is authorized");
    }

    private static String optional(String text) {
        return text == null || text.isBlank() ? null : text;
    }
}
