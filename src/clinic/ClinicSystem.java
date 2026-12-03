package clinic;

import clinic.Domain.*;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Facade controller: the single entry point for every system operation. Application services share
 * one unit of work, including nested follow-up and waiting-list bookings.
 */
public final class ClinicSystem {
    public static final String LOCATION = "Main clinic";
    public static final ZoneId CLINIC_ZONE = ZoneId.of("America/Toronto");
    final Db db;
    final Clock clock;
    private final PatientCatalog patients;
    private final AvailabilityCatalog catalog;
    private final AppointmentBook book;
    private final ClinicalRecordCatalog records;
    private final CalendarService calendar;
    final AuditLog audit;
    final ClinicPersistence persistence;

    ClinicSystem(ClinicPersistence persistence, Clock clock) {
        this.persistence = persistence;
        this.db = persistence.db();
        this.clock = clock.withZone(CLINIC_ZONE);
        patients = new PatientCatalog(db, this.clock);
        catalog = new AvailabilityCatalog(db, this.clock, patients);
        book = new AppointmentBook(db, this.clock, catalog, patients);
        records = new ClinicalRecordCatalog(db, this.clock, book, patients);
        calendar = new CalendarService(db, this.clock, patients);
        audit = new AuditLog(db, this.clock);
    }

    // Patients
    PatientCatalog.Patient registerPatient(String first, String last, LocalDate birth, String phone, String insurance, String coverage) {
        return patients.registerPatient(first, last, birth, phone, insurance, coverage);
    }
    PatientCatalog.Patient updatePatient(String id, String first, String last, LocalDate birth, String phone, String insurance, String coverage) {
        return patients.updatePatient(id, first, last, birth, phone, insurance, coverage);
    }
    List<PatientCatalog.Patient> searchPatient(Session session, String first, String last, LocalDate birth, String phone, String insurance) {
        return patients.searchPatient(session, first, last, birth, phone, insurance);
    }

    // Directory, availability and referrals
    MedicalService registerService(String name, int minutes, boolean requiresReferral) {
        return catalog.registerService(name, minutes, requiresReferral);
    }
    ClinicProfessional registerProfessional(String first, String last, String title, String specialty, String license, String type) {
        return catalog.registerProfessional(first, last, title, specialty, license, type);
    }
    ClinicProfessional updateProfessional(String id, String first, String last, String title, String specialty, String license, String type) {
        return catalog.updateProfessional(id, first, last, title, specialty, license, type);
    }
    String registerExternalProfessional(String first, String last, String license, String type) {
        return catalog.registerExternalProfessional(first, last, license, type);
    }
    AvailabilityCatalog.CreatedAvailability makeAvailability(Schedule schedule) {
        return catalog.makeAvailability(schedule);
    }
    ImportResult importAvailability(Path path) {
        return catalog.importAvailability(path);
    }
    AvailabilityCatalog.PreparedAvailabilityExport exportAvailability(Path path) {
        return catalog.exportAvailability(path);
    }
    List<AvailabilityCatalog.Offering> viewOfferings(Session session, String id, LocalDate from, LocalDate to) {
        return catalog.viewOfferings(session, id, from, to);
    }
    AvailabilityCatalog.Referral issueReferral(Session session, String patientId, ReferralType kind, String target,
                                               String reason, Integer priority) {
        return catalog.issueReferral(session, patientId, kind, target, reason, priority);
    }
    AvailabilityCatalog.ReferralChange updateReferralStatus(Session session, String id, boolean active) {
        return catalog.updateReferralStatus(session, id, active);
    }

    // Scheduling, resources and the waiting list
    List<AvailabilitySlot> searchAvailability(String serviceId, String professionalId, String specialtyName,
                                              LocalDate from, LocalDate to) {
        return book.searchAvailability(serviceId, professionalId, specialtyName, from, to);
    }
    Appointment requestAppointment(Session session, String patientId, String serviceId, String slotId,
                                   RequestChannel channel, String referralId, String entryId) {
        return book.requestAppointment(session, patientId, serviceId, slotId, channel, referralId, entryId);
    }
    Appointment requestOwnAppointment(String actor, String serviceId, String slotId, RequestChannel channel, String referralId) {
        return book.requestOwnAppointment(actor, serviceId, slotId, channel, referralId);
    }
    Appointment confirmAppointment(Session actor, String id) {
        return book.confirmAppointment(actor, id);
    }
    Appointment rescheduleAppointment(Session actor, String id, String slotId) {
        return book.rescheduleAppointment(actor, id, slotId);
    }
    AppointmentBook.Cancellation cancelAppointment(Session actor, String id) {
        return book.cancelAppointment(actor, id);
    }
    AppointmentBook.Cancellation cancelOwnAppointment(String actor, String id) {
        return book.cancelOwnAppointment(actor, id);
    }
    AppointmentBook.Resource manageResource(Session actor, String id, String type, String name, String status, String roleType) {
        return book.manageResource(actor, id, type, name, status, roleType);
    }
    void requireResource(Session actor, String serviceId, String resourceId, int quantity) {
        book.requireResource(actor, serviceId, resourceId, quantity);
    }
    AppointmentBook.WaitingListEntry joinWaitingList(Session actor, String patient, String service, String professional,
                                                     String specialty, LocalDate from, LocalDate to, String referral) {
        return book.joinWaitingList(actor, patient, service, professional, specialty, from, to, referral);
    }
    AppointmentBook.WaitingListEntry joinOwnWaitingList(String patient, String serviceId, String professional,
                                                        String specialtyName, LocalDate from, LocalDate to, String referralId) {
        return book.joinOwnWaitingList(patient, serviceId, professional, specialtyName, from, to, referralId);
    }
    AppointmentBook.WaitingListEntry changeWaitingListPriority(Session actor, String id, int rank) {
        return book.changeWaitingListPriority(actor, id, rank);
    }
    AppointmentBook.WaitingListEntry removeWaitingListEntry(Session actor, String id) {
        return book.removeWaitingListEntry(actor, id);
    }
    AppointmentBook.WaitingListContact contactWaitingList(Session actor, String action, String entryId, String slotId) {
        return book.contactWaitingList(actor, action, entryId, slotId);
    }

    // Arrival and clinical records
    List<ClinicalRecordCatalog.AppointmentMatch> searchAppointment(Session session, String patientId, LocalDate date) {
        return records.searchAppointment(session, patientId, date);
    }
    ClinicalRecordCatalog.Arrival registerArrival(Session session, String appointmentId) {
        return records.registerArrival(session, appointmentId);
    }
    ClinicalRecordCatalog.Consultation recordConsultation(Session session, String appointmentId, String observations,
            String diagnoses, String treatmentRecommendations, String followUpRequirements, String additionalNotes) {
        return records.recordConsultation(session, appointmentId, observations, diagnoses, treatmentRecommendations,
                followUpRequirements, additionalNotes);
    }
    ClinicalRecordCatalog.RecordView viewClinicalRecord(Session session, String patientId) {
        return records.viewClinicalRecord(session, patientId);
    }
    ClinicalRecordCatalog.FollowUp requestFollowUp(Session session, String consultationId, String serviceId, String slotId, String referralId) {
        return records.requestFollowUp(session, consultationId, serviceId, slotId, referralId);
    }

    // Calendar
    CalendarService.PreparedExport exportAppointmentsToICal(Session session, ExportSelector selector, Optional<LocalDate> from, Path destination) {
        return calendar.prepareExport(session, selector, from, destination);
    }
}
