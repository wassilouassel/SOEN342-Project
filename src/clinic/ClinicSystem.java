package clinic;

import clinic.Domain.Session;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/** Application services share one unit of work, including nested follow-up and waiting-list bookings. */
public final class ClinicSystem {
    public static final String LOCATION = "Main clinic";
    public static final ZoneId CLINIC_ZONE = ZoneId.of("America/Toronto");
    final Db db;
    final Clock clock;
    final PatientCatalog patients;
    final AvailabilityCatalog catalog;
    final AppointmentBook book;
    final ClinicalRecordCatalog records;
    final CalendarService calendar;
    final AuditLog audit;
    final ClinicPersistence persistence;

    ClinicSystem(ClinicPersistence persistence, Clock clock) {
        this.persistence = persistence;
        this.db = persistence.db();
        this.clock = clock.withZone(CLINIC_ZONE);
        patients = new PatientCatalog(db, this.clock);
        catalog = new AvailabilityCatalog(db, this.clock);
        book = new AppointmentBook(db, this.clock, catalog);
        records = new ClinicalRecordCatalog(db, this.clock, book);
        calendar = new CalendarService(db, this.clock);
        audit = new AuditLog(db, this.clock);
    }

    CalendarService.PreparedExport exportAppointmentsToICal(Session session, ExportSelector selector, Optional<LocalDate> from, Path destination) {
        return calendar.prepareExport(session, selector, from, destination);
    }
}
