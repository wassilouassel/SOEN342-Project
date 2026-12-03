package clinic;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static clinic.Domain.Role.ADMINISTRATIVE_STAFF;
import static clinic.Domain.Session;

public final class CalendarService {
    record PreparedExport(Path destination, int eventCount, ExportFile.Publication publication) {}
    record CalendarPublication(ICalGateway gateway, List<ICalEventData> events, Instant stamp, Path destination)
            implements ExportFile.Publication {
        @Override public void publish() throws IOException { gateway.writeCalendar(events, stamp, destination); }
    }

    private final Db db;
    private final Clock clock;
    private final PatientCatalog patients;
    private final ICalGateway gateway = new ICalExporter();

    CalendarService(Db db, Clock clock, PatientCatalog patients) {
        this.db = db;
        this.patients = patients;
        this.clock = clock.withZone(ClinicSystem.CLINIC_ZONE);
    }

    PreparedExport prepareExport(Session session, ExportSelector selector,
                                 Optional<LocalDate> startDate, Path destination) {
        if (session == null || session.role() != ADMINISTRATIVE_STAFF
                || session.actorId() == null || session.actorId().isBlank()) {
            throw new ClinicException("accessDenied", "Calendar export requires administrative staff");
        }
        if (selector == null || selector.kind() == null || selector.value() == null || selector.value().isBlank()) {
            throw new ClinicException("invalidInput", "Exactly one calendar selection is required");
        }
        if (startDate == null) throw new ClinicException("invalidInput", "Supply a valid optional start date");
        Path target;
        try {
            target = ExportFile.destination(destination, ".ics");
        } catch (IOException e) {
            throw new ClinicException("exportFailed", "Choose a writable iCalendar destination that is not a database");
        }
        db.protectDestination(target);
        LocalDate from = startDate.orElseGet(() -> LocalDate.now(clock));
        if (from.getYear() < 1 || from.getYear() > 9999) {
            throw new ClinicException("invalidInput", "Start date must have a year from 0001 to 9999");
        }
        String value = selector.value().strip();
        String summary = "Clinic appointment";
        String predicate;
        switch (selector.kind()) {
            case PROFESSIONAL -> {
                if (db.rows("""
                        SELECT professionalID FROM HealthcareProfessionals
                        WHERE professionalID = ? AND discriminatorType = 'CLINIC'
                        """, value).isEmpty()) {
                    throw new ClinicException("notFound", "Unknown clinic professional");
                }
                predicate = "a.professionalID = ?";
            }
            case PATIENT -> {
                var patient = patients.findPatient(value).orElseThrow(() -> new ClinicException("notFound", "Unknown patient"));
                summary += " - " + patient.firstName() + " " + patient.lastName();
                predicate = "a.patientID = ?";
            }
            case REFERRAL_TYPE -> {
                value = value.toUpperCase(Locale.ROOT);
                if (!value.equals("SPECIALTY") && !value.equals("PROFESSIONAL")) {
                    throw new ClinicException("invalidInput", "Referral type must be SPECIALTY or PROFESSIONAL");
                }
                predicate = "a.referralID IN (SELECT referralID FROM Referrals WHERE referralType = ?)";
            }
            default -> throw new AssertionError("Unhandled calendar selector");
        }

        // Filter on canonical local timestamps before projection to UTC. Never read clinical fields.
        List<Db.Row> rows = db.rows("""
                SELECT a.appointmentID, a.dateTime, a.endTime, u.uid
                FROM Appointments AS a
                LEFT JOIN CalendarEventUids AS u ON u.appointmentID = a.appointmentID
                WHERE a.dateTime >= ? AND a.status IN ('requested', 'confirmed', 'rescheduled')
                  AND %s
                ORDER BY a.dateTime, a.appointmentID
                """.formatted(predicate), Db.dateTime(from.atStartOfDay()), value);
        List<ICalEventData> events = new ArrayList<>();
        var offsets = clock.getZone().getRules();
        for (Db.Row row : rows) {
            var startTime = LocalDateTime.parse(row.text("dateTime"));
            var endTime = LocalDateTime.parse(row.text("endTime"));
            var startOffsets = offsets.getValidOffsets(startTime);
            var endOffsets = offsets.getValidOffsets(endTime);
            if (startOffsets.size() != 1 || endOffsets.size() != 1) {
                throw new ClinicException("exportFailed", "An existing appointment has an ambiguous or nonexistent clinic time");
            }
            var start = startTime.toInstant(startOffsets.get(0));
            var end = endTime.toInstant(endOffsets.get(0));
            if (!end.isAfter(start) || start.atOffset(ZoneOffset.UTC).getYear() < 1
                    || end.atOffset(ZoneOffset.UTC).getYear() > 9999) {
                throw new ClinicException("exportFailed", "An existing appointment cannot be represented as a valid UTC interval");
            }
            String uid = row.text("uid");
            if (uid == null) {
                uid = UUID.randomUUID() + "@clinic-calendar.invalid";
                db.exec("INSERT INTO CalendarEventUids (appointmentID, uid) VALUES (?, ?)", row.text("appointmentID"), uid);
            }
            events.add(new ICalEventData(uid, start, end, summary));
        }
        var data = List.copyOf(events);
        var stamp = clock.instant();
        return new PreparedExport(target, data.size(), new CalendarPublication(gateway, data, stamp, target));
    }
}
