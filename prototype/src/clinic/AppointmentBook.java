package clinic;

import clinic.Domain.*;
import java.time.*;
import java.util.*;
import static clinic.Domain.overlaps;

/** Reservation ledger. Called only while the façade monitor is held. */
final class AppointmentBook {
    private final Map<String, Appointment> appointments = new LinkedHashMap<>();

    List<Appointment> appointments() { return List.copyOf(appointments.values()); }

    Appointment find(String id) {
        Appointment appointment = appointments.get(id);
        if (appointment == null) throw new ClinicException("notFound", "Appointment not found: " + id);
        return appointment;
    }

    void replace(Appointment appointment) { appointments.replace(appointment.id(), appointment); }

    List<Appointment> searchByPatientAndDate(String patientId, LocalDate date) {
        return appointments.values().stream().filter(a -> a.patientId().equals(patientId)
                && a.dateTime().toLocalDate().equals(date)).toList();
    }

    boolean professionalAvailable(AvailabilitySlot slot, LocalDateTime end) {
        return appointments.values().stream().noneMatch(a -> a.slotId().equals(slot.id())
                || (a.professionalId().equals(slot.professionalId())
                && overlaps(slot.start(), end, a.dateTime(), a.endTime())));
    }

    boolean patientAvailable(String patientId, LocalDateTime start, LocalDateTime end) {
        return appointments.values().stream().noneMatch(a -> a.patientId().equals(patientId)
                && overlaps(start, end, a.dateTime(), a.endTime()));
    }

    Appointment reserve(Patient patient, MedicalService service, AvailabilitySlot slot,
                        String location, RequestChannel channel, String referralId) {
        LocalDateTime end = slot.start().plusMinutes(service.durationMinutes());
        if (!professionalAvailable(slot, end) || !patientAvailable(patient.id(), slot.start(), end))
            throw new ClinicException("slotUnavailable", "Professional, patient, or whole slot already reserved");
        Appointment a = new Appointment("A" + (appointments.size() + 1), patient.id(), service.id(),
                slot.professionalId(), location, slot.id(), slot.start(), end, AppointmentStatus.REQUESTED,
                "staff", channel, referralId, null, null);
        appointments.put(a.id(), a);
        return a;
    }
}
