package clinic;

import clinic.Domain.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import static clinic.Domain.*;

/** Single-process transaction boundary: every public operation acquires this same monitor. */
public final class ClinicSystem {
    public static final String LOCATION = "Main clinic";
    public static final ZoneId CLINIC_ZONE = ZoneId.of("America/Toronto");
    private final Clock clock;
    private final AvailabilityCatalog catalog = new AvailabilityCatalog();
    private final AppointmentBook book = new AppointmentBook();
    private final CsvAvailabilityStore csv = new CsvAvailabilityStore();
    private final PatientCatalog patients = new PatientCatalog();
    private final ClinicalRecordCatalog records = new ClinicalRecordCatalog();
    private final AuditLog audit = new AuditLog();
    private final Map<String, MedicalService> services = new LinkedHashMap<>();
    private final Map<String, Referral> referrals = new LinkedHashMap<>();

    public ClinicSystem(Clock clock) { this.clock = Objects.requireNonNull(clock).withZone(CLINIC_ZONE); }
    public ClinicSystem() { this(Clock.system(CLINIC_ZONE)); }
    private LocalDateTime now() { return LocalDateTime.now(clock); }

    public synchronized Patient registerPatient(String first, String last, LocalDate birth, String phone, String insurance) {
        Patient patient = patients.registerPatient(first, last, birth, phone, insurance, now().toLocalDate());
        records.createForPatient(patient.id());
        return patient;
    }

    public synchronized List<Patient> searchPatient(String query) { return patients.searchPatient(query); }

    public synchronized MedicalService registerService(String name, int minutes, boolean requiresReferral) {
        name = text(name, "Service name");
        if (minutes < 1 || minutes > 1440) throw new ClinicException("invalidInput", "Duration must be 1–1440 minutes");
        MedicalService service = new MedicalService("M" + (services.size() + 1), name, minutes, requiresReferral);
        services.put(service.id(), service); return service;
    }

    public synchronized ClinicProfessional registerProfessional(String first, String last, String title, String specialty) {
        return catalog.registerProfessional(first, last, title, specialty);
    }

    public synchronized Referral registerReferral(String patientId, String professionalId, String specialty, boolean active) {
        patients.find(patientId);
        Referral r = new Referral("R" + (referrals.size() + 1), patientId, professionalId, specialty, active);
        if (r.referralType() == ReferralType.PROFESSIONAL) catalog.professional(r.professionalId());
        referrals.put(r.id(), r); return r;
    }

    public synchronized List<AvailabilitySlot> makeAvailability(Schedule schedule) { return catalog.makeAvailability(schedule); }

    /** Advisory, professional-only conflicts. One candidate per whole offered slot, starting at its start. */
    public synchronized List<AvailabilitySlot> searchAvailability(String serviceId, String professionalId, LocalDate from, LocalDate to) {
        MedicalService service = service(serviceId); catalog.professional(professionalId);
        if (from == null || to == null || from.isAfter(to)) throw new ClinicException("invalidInput", "Invalid date range");
        LocalDateTime current = now();
        return catalog.slots().stream().filter(s -> s.professionalId().equals(professionalId)
                && !s.start().toLocalDate().isBefore(from) && !s.start().toLocalDate().isAfter(to)
                && s.start().isAfter(current) && !s.start().plusMinutes(service.durationMinutes()).isAfter(s.end())
                && book.professionalAvailable(s, s.start().plusMinutes(service.durationMinutes())))
                .sorted(Comparator.comparing(AvailabilitySlot::start)).toList();
    }

    public synchronized Appointment requestAppointment(String patientId, String serviceId, String slotId,
                                                        RequestChannel channel, String referralId) {
        Patient patient = patients.find(patientId); MedicalService service = service(serviceId);
        AvailabilitySlot slot = catalog.slot(slotId);
        ClinicProfessional professional = catalog.professional(slot.professionalId());
        if (channel == null) throw new ClinicException("invalidInput", "Choose CLINIC or PHONE");
        LocalDateTime end = slot.start().plusMinutes(service.durationMinutes());
        if (!slot.start().isAfter(now()) || end.isAfter(slot.end()))
            throw new ClinicException("slotUnavailable", "Appointment must be strictly future and fit entirely within one slot");
        if (!book.professionalAvailable(slot, end) || !book.patientAvailable(patientId, slot.start(), end))
            throw new ClinicException("slotUnavailable", "Professional, patient, or whole slot already reserved");
        referralId = referralId == null || referralId.isBlank() ? null : referralId.strip();
        if (referralId == null && service.requiresReferral())
            throw new ClinicException("referralRequired", "This service requires a referral");
        if (referralId != null) {
            Referral r = referrals.get(referralId);
            if (r == null || !r.active() || !r.patientId().equals(patientId) || !r.matches(professional))
                throw new ClinicException("referralInvalid", "Referral missing, inactive, or patient/target mismatch");
        }
        return book.reserve(patient, service, slot, LOCATION, channel, referralId);
    }

    public synchronized Appointment confirmAppointment(Session session, String appointmentId) {
        LocalDateTime occurredAt = now();
        Appointment appointment = null;
        try {
            requireRole(session, Role.ADMINISTRATIVE_STAFF);
            appointment = book.find(appointmentId);
            if (appointment.status() != AppointmentStatus.REQUESTED)
                throw new ClinicException("invalidState", "Only a requested appointment can be confirmed");
            Appointment confirmed = appointment.withStatus(AppointmentStatus.CONFIRMED);
            book.replace(confirmed);
            auditAppointment(session, confirmed, "confirmAppointment", null, occurredAt);
            return confirmed;
        } catch (ClinicException e) {
            auditAppointment(session, appointment, "confirmAppointment", e.code(), occurredAt);
            throw e;
        }
    }

    public synchronized List<Appointment> searchAppointment(Session session, String patientId, LocalDate date) {
        LocalDateTime occurredAt = now();
        Patient patient = null;
        try {
            requireRole(session, Role.ADMINISTRATIVE_STAFF);
            patient = patients.find(patientId);
            if (date == null) throw new ClinicException("invalidInput", "Appointment date is required");
            List<Appointment> results = book.searchByPatientAndDate(patient.id(), date);
            audit.record(session, patient.id(), null, "searchAppointment", null, occurredAt);
            return results;
        } catch (ClinicException e) {
            audit.record(session, patient == null ? null : patient.id(), null, "searchAppointment", e.code(), occurredAt);
            throw e;
        }
    }

    public synchronized Appointment registerArrival(Session session, String appointmentId) {
        LocalDateTime occurredAt = now();
        Appointment appointment = null;
        try {
            appointment = book.find(appointmentId);
            requireRole(session, Role.ADMINISTRATIVE_STAFF);
            if (appointment.status() != AppointmentStatus.CONFIRMED)
                throw new ClinicException("invalidState", "Appointment is not confirmed");
            if (!appointment.dateTime().toLocalDate().equals(occurredAt.toLocalDate()))
                throw new ClinicException("wrongDate", "Appointment is not today in the clinic's time zone");
            if (appointment.arrivalTime() != null)
                throw new ClinicException("alreadyArrived", "Arrival already registered at " + appointment.arrivalTime());
            Appointment arrived = appointment.withArrival(occurredAt, session.actorId());
            book.replace(arrived);
            auditAppointment(session, arrived, "registerArrival", null, occurredAt);
            return arrived;
        } catch (ClinicException e) {
            auditAppointment(session, appointment, "registerArrival", e.code(), occurredAt);
            throw e;
        }
    }

    public synchronized Consultation recordConsultation(Session session, String appointmentId, String observations,
                                                        String diagnoses, String treatmentRecommendations,
                                                        String followUpRequirements) {
        LocalDateTime occurredAt = now();
        Appointment appointment = null;
        try {
            appointment = book.find(appointmentId);
            requireRole(session, Role.HEALTHCARE_PROFESSIONAL);
            if (!appointment.professionalId().equals(session.actorId()))
                throw new ClinicException("accessDenied", "Only the assigned professional can record the consultation");
            if (appointment.status() != AppointmentStatus.CONFIRMED || appointment.arrivalTime() == null)
                throw new ClinicException("invalidState", "Appointment must be confirmed and arrived");
            ClinicalRecord record = records.find(appointment.patientId());
            if (record.consultations().stream().anyMatch(c -> c.appointmentId().equals(appointmentId)))
                throw new ClinicException("invalidState", "Consultation already recorded");

            observations = cleanClinicalText(observations);
            diagnoses = cleanClinicalText(diagnoses);
            treatmentRecommendations = cleanClinicalText(treatmentRecommendations);
            followUpRequirements = cleanClinicalText(followUpRequirements);
            if (observations.isEmpty() && diagnoses.isEmpty() && treatmentRecommendations.isEmpty()
                    && followUpRequirements.isEmpty())
                throw new ClinicException("invalidInput", "At least one clinical field is required");

            // All domain checks precede the two in-memory writes under the same façade monitor.
            Appointment completed = appointment.withStatus(AppointmentStatus.COMPLETED);
            Consultation consultation = records.addConsultation(record, appointment.id(), observations, diagnoses,
                    treatmentRecommendations, followUpRequirements);
            book.replace(completed);
            auditAppointment(session, completed, "recordConsultation", null, occurredAt);
            return consultation;
        } catch (ClinicException e) {
            auditAppointment(session, appointment, "recordConsultation", e.code(), occurredAt);
            throw e;
        }
    }

    private static void requireRole(Session session, Role role) {
        if (session == null || session.role() != role || session.actorId() == null || session.actorId().isBlank())
            throw new ClinicException("accessDenied", "A simulated operator ID with role " + role + " is required");
    }

    private static String cleanClinicalText(String value) { return value == null ? "" : value.strip(); }

    private void auditAppointment(Session session, Appointment appointment, String operation, String failureCode,
                                  LocalDateTime occurredAt) {
        audit.record(session, appointment == null ? null : appointment.patientId(),
                appointment == null ? null : appointment.id(), operation, failureCode, occurredAt);
    }

    public synchronized ImportResult importAvailability(Path path) throws IOException { return catalog.importRows(csv.read(path)); }
    public synchronized void exportAvailability(Path path) throws IOException { csv.write(path, catalog.slots(), catalog.professionals()); }

    public synchronized List<Patient> patients() { return patients.patients(); }
    public synchronized List<MedicalService> services() { return List.copyOf(services.values()); }
    public synchronized List<ClinicProfessional> professionals() { return catalog.professionals(); }
    public synchronized List<AvailabilitySlot> slots() { return catalog.slots(); }
    public synchronized List<Schedule> schedules() { return catalog.schedules(); }
    public synchronized List<Appointment> appointments() { return book.appointments(); }
    public synchronized List<Referral> referrals() { return List.copyOf(referrals.values()); }

    public synchronized List<AuditEntry> auditEntries() { return audit.entries(); }

    // Package-private inspection for integration tests, not a CLI clinical-record read operation (O06).
    synchronized ClinicalRecord clinicalRecord(String patientId) { return records.find(patientId); }

    private MedicalService service(String id) {
        MedicalService s = services.get(id);
        if (s == null) throw new ClinicException("notFound", "Service not found: " + id);
        return s;
    }
}
