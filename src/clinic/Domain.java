package clinic;

import java.time.*;
import java.util.*;

/** Immutable data passed between the CLI and the application services. */
public final class Domain {
    private Domain() {}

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

    public record Schedule(String professionalId, LocalDate effectiveFrom, LocalDate effectiveTo,
                           Recurrence recurrence, Set<DayOfWeek> weekdays, Integer dayOfMonth,
                           LocalTime startTime, LocalTime endTime, int slotMinutes) {
        public Schedule {
            weekdays = weekdays == null ? Set.of() : Set.copyOf(weekdays);
        }
    }

    public record Appointment(String id, String patientId, String serviceId, String professionalId,
                              String location, String slotId, LocalDateTime dateTime, LocalDateTime endTime,
                              AppointmentStatus status, String requestedBy, RequestChannel channel, String referralId,
                              LocalDateTime arrivalTime, String arrivalRegisteredBy, String notes) {}

    public enum ReferralType { SPECIALTY, PROFESSIONAL }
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

}
