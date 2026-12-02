package clinic;

import java.time.*;
import java.util.*;

/** Immutable values; all mutations go through ClinicSystem. */
public final class Domain {
    private Domain() {}

    public record Patient(String id, String firstName, String lastName, LocalDate dateOfBirth,
                          String phoneNumber, String insuranceNumber) {}
    public record ClinicProfessional(String id, String firstName, String lastName,
                                     String title, String specialty) {}
    public record MedicalService(String id, String name, int durationMinutes, boolean requiresReferral) {}
    public record AvailabilitySlot(String id, String professionalId, LocalDateTime start, LocalDateTime end) {}
    public enum Recurrence { WEEKLY, MONTHLY }
    public enum RequestChannel { CLINIC, PHONE }
    public enum AppointmentStatus {
        REQUESTED, CONFIRMED, RESCHEDULED, CANCELLED, COMPLETED;

        @Override public String toString() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Role { ADMINISTRATIVE_STAFF, HEALTHCARE_PROFESSIONAL }
    /** Caller-supplied identity for the demo; not proof of authentication. */
    public record Session(String actorId, Role role) {}

    public record Schedule(String professionalId, LocalDate from, LocalDate to,
                           Recurrence recurrence, Set<DayOfWeek> weekdays, Integer dayOfMonth,
                           LocalTime start, LocalTime end, int slotMinutes) {
        public Schedule {
            weekdays = weekdays == null ? Set.of() : Set.copyOf(weekdays);
        }
    }

    public record Appointment(String id, String patientId, String serviceId, String professionalId,
                              String location, String slotId, LocalDateTime dateTime, LocalDateTime endTime,
                              AppointmentStatus status, String requestedBy, RequestChannel channel, String referralId,
                              LocalDateTime arrivalTime, String arrivalRegisteredBy) {
        Appointment withStatus(AppointmentStatus newStatus) {
            return new Appointment(id, patientId, serviceId, professionalId, location, slotId, dateTime, endTime,
                    newStatus, requestedBy, channel, referralId, arrivalTime, arrivalRegisteredBy);
        }

        Appointment withArrival(LocalDateTime time, String staffId) {
            return new Appointment(id, patientId, serviceId, professionalId, location, slotId, dateTime, endTime,
                    status, requestedBy, channel, referralId, time, staffId);
        }
    }

    public record Consultation(String id, String appointmentId, String observations, String diagnoses,
                               String treatmentRecommendations, String followUpRequirements) {}
    public record ClinicalRecord(String patientId, List<Consultation> consultations) {
        public ClinicalRecord { consultations = List.copyOf(consultations); }
    }

    public enum AuditOutcome { SUCCESS, REJECTED }
    public record AuditEntry(LocalDateTime occurredAt, String actorId, String patientId, String appointmentId,
                             String operation, AuditOutcome outcome, String failureCode) {}
    public enum ReferralType { SPECIALTY, PROFESSIONAL }

    /** Demo referral; exactly one target. The full system also records an issuer. */
    public record Referral(String id, String patientId, String professionalId, String specialty, boolean active) {
        public Referral {
            professionalId = professionalId == null || professionalId.isBlank() ? null : professionalId.strip();
            specialty = specialty == null || specialty.isBlank() ? null : specialty.strip();
            if ((professionalId == null) == (specialty == null))
                throw new ClinicException("invalidInput", "Referral must target either a specialty or a professional, not both");
        }

        public ReferralType referralType() {
            return specialty != null ? ReferralType.SPECIALTY : ReferralType.PROFESSIONAL;
        }

        boolean matches(ClinicProfessional professional) {
            return switch (referralType()) {
                case PROFESSIONAL -> professionalId.equals(professional.id());
                case SPECIALTY -> specialty.equalsIgnoreCase(professional.specialty());
            };
        }
    }
    public record ImportResult(int professionalsCreated, int slotsCreated) {}
    public record CsvRow(String firstName, String lastName, String title, String specialty,
                         LocalDate date, LocalTime start, LocalTime end) {}

    static String text(String value, String label) {
        if (value == null || value.isBlank()) throw new ClinicException("invalidInput", label + " is required");
        return value.strip();
    }

    static String key(String... values) {
        // Length-delimited rather than delimiter-separated, so names cannot cause key collisions.
        StringBuilder key = new StringBuilder();
        for (String value : values) {
            String normalized = value.strip().toLowerCase(Locale.ROOT);
            key.append(normalized.length()).append(':').append(normalized);
        }
        return key.toString();
    }

    static boolean overlaps(LocalDateTime a, LocalDateTime b, LocalDateTime c, LocalDateTime d) {
        return a.isBefore(d) && c.isBefore(b);
    }
}
