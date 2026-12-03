package clinic;

import clinic.Domain.*;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import static clinic.Domain.*;

/** Owns directory definitions and offered time. AppointmentBook owns reservations. */
final class AvailabilityCatalog {
    record CreatedAvailability(String scheduleId, List<AvailabilitySlot> slots) {
        CreatedAvailability { slots = List.copyOf(slots); }
    }
    record Offering(AvailabilitySlot slot, String scheduleId, String status) {}
    record Referral(String id, ReferralType targetKind, boolean active) {}
    record ReferralChange(String patientId, Referral status) {}
    record PreparedAvailabilityExport(int slots, ExportFile.Publication publication) {}
    record AvailabilityCsvContent(String csv) implements ExportFile.Content {
        @Override public void write(BufferedWriter output) throws IOException { output.write(csv); }
    }
    record AvailabilityPublication(Path target, ExportFile.Content content) implements ExportFile.Publication {
        @Override public void publish() throws IOException { ExportFile.replace(target, content); }
    }

    private static final String IMPORT_LICENSE_PREFIX = "CSV-IMPORT:";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
    private static final String PROFESSIONALS = """
            SELECT p.*, s.name AS specialty FROM HealthcareProfessionals p
            LEFT JOIN Specialties s USING (specialtyID) WHERE p.discriminatorType='CLINIC'
            """;
    private final Db db;
    private final Clock clock;
    private final PatientCatalog patients;
    private final CsvAvailabilityStore csv = new CsvAvailabilityStore();

    AvailabilityCatalog(Db db, Clock clock, PatientCatalog patients) { this.db = db; this.clock = clock; this.patients = patients; }

    private List<ClinicProfessional> professionals() {
        return db.rows(PROFESSIONALS + " ORDER BY professionalID").stream().map(AvailabilityCatalog::professionalRow).toList();
    }
    ClinicProfessional professional(String id) {
        return professionalRow(required(db.rows(PROFESSIONALS + " AND professionalID=?", id), "Clinic professional", id));
    }
    private static ClinicProfessional professionalRow(Db.Row row) {
        return new ClinicProfessional(row.text("professionalID"), row.text("firstName"), row.text("lastName"),
                row.text("title"), row.text("specialty"));
    }

    ClinicProfessional registerProfessional(String first, String last, String title, String specialty, String license, String type) {
        return saveProfessional(null, first, last, title, specialty, license, type);
    }
    ClinicProfessional updateProfessional(String id, String first, String last, String title, String specialty, String license, String type) {
        professional(id);
        return saveProfessional(id, first, last, title, specialty, license, type);
    }
    private ClinicProfessional saveProfessional(String id, String first, String last, String title, String specialty, String license, String type) {
        first = text(first, "First name"); last = text(last, "Last name"); title = text(title, "Title");
        specialty = text(specialty, "Specialty"); license = text(license, "License number");
        type = professionalType(type);
        requireUniqueLicense(license, id);
        String specialtyId = ensureSpecialty(specialty);
        if (id == null) {
            id = db.nextId("HealthcareProfessionals", "professionalID", "PRO");
            insertProfessional(id, first, last, title, specialtyId, license, type);
        } else {
            db.exec("""
                    UPDATE HealthcareProfessionals SET firstName=?, lastName=?, title=?, specialtyID=?, licenseNumber=?, professionalType=?
                    WHERE professionalID=?
                    """, first, last, title, specialtyId, license, type, id);
        }
        return professional(id);
    }
    String registerExternalProfessional(String first, String last, String license, String type) {
        first = text(first, "First name"); last = text(last, "Last name"); license = text(license, "License number");
        type = professionalType(type);
        requireUniqueLicense(license, null);
        String id = db.nextId("HealthcareProfessionals", "professionalID", "PRO");
        db.exec("""
                INSERT INTO HealthcareProfessionals (professionalID,discriminatorType,firstName,lastName,licenseNumber,professionalType)
                VALUES (?, 'EXTERNAL', ?, ?, ?, ?)
                """, id, first, last, license, type);
        return id;
    }
    private static String professionalType(String type) {
        type = text(type, "Professional type").toLowerCase(Locale.ROOT);
        if (!Set.of("family_physician", "specialist_physician", "nurse", "other").contains(type))
            throw new ClinicException("invalidInput", "Unknown professional type");
        return type;
    }
    private void requireUniqueLicense(String license, String id) {
        if (license.toUpperCase(Locale.ROOT).startsWith(IMPORT_LICENSE_PREFIX))
            throw new ClinicException("invalidInput", "CSV-IMPORT: license namespace is reserved for imports");
        if (!db.rows("""
                SELECT professionalID FROM HealthcareProfessionals WHERE licenseNumber=? COLLATE NOCASE
                    AND professionalID <> coalesce(?, '')
                """, license, id).isEmpty())
            throw new ClinicException("duplicateProfessional", "License number is already registered");
    }
    private void insertProfessional(String id, String first, String last, String title, String specialtyId, String license, String type) {
        db.exec("""
                INSERT INTO HealthcareProfessionals
                (professionalID, discriminatorType, firstName, lastName, title, specialtyID, licenseNumber, professionalType)
                VALUES (?, 'CLINIC', ?, ?, ?, ?, ?, ?)
                """, id, first, last, title, specialtyId, license, type);
    }
    private String ensureSpecialty(String name) {
        String id = lookupSpecialty(name);
        if (id != null) return id;
        id = db.nextId("Specialties", "specialtyID", "SP");
        db.exec("INSERT INTO Specialties (specialtyID,name) VALUES (?,?)", id, name);
        return id;
    }
    private String lookupSpecialty(String name) {
        var matches = db.rows("SELECT specialtyID,name FROM Specialties ORDER BY specialtyID").stream()
                .filter(row -> key(row.text("name")).equals(key(name))).toList();
        if (matches.size() > 1) throw new ClinicException("invalidInput", "Specialty name is ambiguous: " + name);
        return matches.isEmpty() ? null : matches.get(0).text("specialtyID");
    }
    String specialtyId(String name) {
        String id = lookupSpecialty(text(name, "Specialty"));
        if (id == null) throw new ClinicException("notFound", "Specialty not found: " + name);
        return id;
    }

    MedicalService registerService(String name, int minutes, boolean requiresReferral) {
        name = text(name, "Service name");
        if (minutes <= 0) throw new ClinicException("invalidInput", "Duration must be positive");
        if (!db.rows("SELECT serviceID FROM MedicalServices WHERE name=? COLLATE NOCASE", name).isEmpty())
            throw new ClinicException("duplicateService", "Service name is already registered");
        String id = db.nextId("MedicalServices", "serviceID", "M");
        db.exec("INSERT INTO MedicalServices (serviceID,name,durationMinutes,requiresReferral) VALUES (?,?,?,?)",
                id, name, minutes, requiresReferral ? 1 : 0);
        return new MedicalService(id, name, minutes, requiresReferral);
    }
    MedicalService service(String id) {
        return serviceRow(required(db.rows("SELECT * FROM MedicalServices WHERE serviceID=?", id), "Service", id));
    }
    private static MedicalService serviceRow(Db.Row row) {
        return new MedicalService(row.text("serviceID"), row.text("name"), row.integer("durationMinutes"),
                row.integer("requiresReferral") != 0);
    }

    private List<AvailabilitySlot> slots() {
        return db.rows("SELECT * FROM AvailabilitySlots ORDER BY slotDate,startTime,slotID")
                .stream().map(AvailabilityCatalog::slotRow).toList();
    }
    private static AvailabilitySlot slotRow(Db.Row row) {
        LocalDate date = LocalDate.parse(row.text("slotDate"));
        return new AvailabilitySlot(row.text("slotID"), row.text("professionalID"),
                date.atTime(LocalTime.parse(row.text("startTime"))), date.atTime(LocalTime.parse(row.text("endTime"))));
    }
    List<Offering> viewOfferings(Session session, String id, LocalDate from, LocalDate to) {
        if (session == null || session.actorId() == null || session.actorId().isBlank())
            throw new ClinicException("accessDenied", "A simulated staff or clinic professional identity is required");
        if (session.role() == Role.ADMINISTRATIVE_STAFF) {
            professional(id);
        } else if (session.role() != Role.HEALTHCARE_PROFESSIONAL || !session.actorId().equals(id)
                || db.rows("""
                        SELECT 1 FROM HealthcareProfessionals WHERE professionalID=? AND discriminatorType='CLINIC'
                        """, id).isEmpty()) {
            throw new ClinicException("accessDenied", "Only a clinic professional may view their own offerings");
        }
        validateDates(from, to);
        return db.rows("""
                SELECT s.*, CASE WHEN s.status='blocked' THEN 'blocked'
                    WHEN EXISTS (SELECT 1 FROM Appointments a WHERE a.slotID=s.slotID AND a.status<>'cancelled') THEN 'booked'
                    ELSE s.status END AS offeringStatus
                FROM AvailabilitySlots s WHERE professionalID=? AND slotDate BETWEEN ? AND ? ORDER BY slotDate,startTime,slotID
                """, id, from.toString(), to.toString()).stream()
                .map(row -> new Offering(slotRow(row), row.text("scheduleID"), row.text("offeringStatus"))).toList();
    }
    CreatedAvailability makeAvailability(Schedule schedule) {
        if (schedule == null) throw new ClinicException("invalidInput", "Schedule is required");
        professional(schedule.professionalId());
        validateDates(schedule.effectiveFrom(), schedule.effectiveTo());
        if (ChronoUnit.DAYS.between(schedule.effectiveFrom(), schedule.effectiveTo()) > 3660)
            throw new ClinicException("invalidInput", "Date range cannot exceed 3661 inclusive days");
        if (schedule.recurrence() == null || !minutePrecision(schedule.startTime()) || !minutePrecision(schedule.endTime())
                || !schedule.startTime().isBefore(schedule.endTime()) || schedule.slotMinutes() <= 0
                || Duration.between(schedule.startTime(), schedule.endTime()).toMinutes() % schedule.slotMinutes() != 0)
            throw new ClinicException("invalidInput", "Use ordered minute-precision times and a positive slot duration dividing the window");
        if (schedule.recurrence() == Recurrence.WEEKLY && schedule.weekdays().isEmpty()
                || schedule.recurrence() == Recurrence.MONTHLY && (schedule.dayOfMonth() == null
                || schedule.dayOfMonth() < 1 || schedule.dayOfMonth() > 31))
            throw new ClinicException("invalidInput", "Weekly recurrence needs weekdays; monthly needs a day from 1 to 31");
        String id = db.nextId("Schedules", "scheduleID", "SCH");
        db.exec("""
                INSERT INTO Schedules (scheduleID,professionalID,validFrom,validTo,recurrence,weekdays,dayOfMonth,startTime,endTime,slotMinutes)
                VALUES (?,?,?,?,?,?,?,?,?,?)
                """, id, schedule.professionalId(), schedule.effectiveFrom().toString(), schedule.effectiveTo().toString(),
                schedule.recurrence().name(), schedule.recurrence() == Recurrence.WEEKLY
                        ? schedule.weekdays().stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(",")) : "",
                schedule.recurrence() == Recurrence.MONTHLY ? schedule.dayOfMonth() : null,
                TIME.format(schedule.startTime()), TIME.format(schedule.endTime()), schedule.slotMinutes());
        List<AvailabilitySlot> slots = new ArrayList<>();
        for (LocalDate day = schedule.effectiveFrom(); !day.isAfter(schedule.effectiveTo()); day = day.plusDays(1)) {
            boolean matches = schedule.recurrence() == Recurrence.WEEKLY ? schedule.weekdays().contains(day.getDayOfWeek())
                    : day.getDayOfMonth() == schedule.dayOfMonth();
            if (!matches) continue;
            // Generated slots partition the window, so checking once per day suffices.
            checkOverlap(schedule.professionalId(), day, schedule.startTime(), schedule.endTime());
            for (LocalTime start = schedule.startTime(); start.isBefore(schedule.endTime()); start = start.plusMinutes(schedule.slotMinutes())) {
                slots.add(insertSlot(schedule.professionalId(), id, day, start, start.plusMinutes(schedule.slotMinutes())));
            }
        }
        return new CreatedAvailability(id, slots);
    }
    private static boolean minutePrecision(LocalTime time) {
        return time != null && time.getSecond() == 0 && time.getNano() == 0;
    }
    private static void validateDates(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.getYear() < 1 || to.getYear() > 9999 || from.isAfter(to))
            throw new ClinicException("invalidInput", "Provide a valid inclusive date range");
    }
    private void checkOverlap(String professionalId, LocalDate date, LocalTime start, LocalTime end) {
        if (!db.rows("""
                SELECT slotID FROM AvailabilitySlots WHERE professionalID=? AND slotDate=? AND startTime < ? AND endTime > ? LIMIT 1
                """, professionalId, date.toString(), TIME.format(end), TIME.format(start)).isEmpty())
            throw new ClinicException("duplicateAvailability", "Overlapping availability for " + professionalId + " on " + date);
    }
    private AvailabilitySlot insertSlot(String professionalId, String scheduleId, LocalDate date, LocalTime start, LocalTime end) {
        String id = db.nextId("AvailabilitySlots", "slotID", "S");
        db.exec("""
                INSERT INTO AvailabilitySlots (slotID,professionalID,scheduleID,slotDate,startTime,endTime,status)
                VALUES (?,?,?,?,?,?,'available')
                """, id, professionalId, scheduleId, date.toString(), TIME.format(start), TIME.format(end));
        return new AvailabilitySlot(id, professionalId, date.atTime(start), date.atTime(end));
    }

    ImportResult importAvailability(Path path) {
        try { return importRows(csv.read(path)); }
        catch (IOException e) { throw new ClinicException("importRejected", "Unable to read UTF-8 availability CSV: " + e.getMessage()); }
    }
    private ImportResult importRows(List<CsvRow> rows) {
        Map<String,List<String>> byIdentity = new HashMap<>();
        for (ClinicProfessional p : professionals()) {
            if (p.specialty() != null)
                byIdentity.computeIfAbsent(key(p.firstName(), p.lastName(), p.title(), p.specialty()), ignored -> new ArrayList<>()).add(p.id());
        }
        int created = 0, record = 1;
        for (CsvRow row : rows) {
            record++;
            try {
                validateDates(row.date(), row.date());
                String identity = key(row.firstName(), row.lastName(), row.title(), row.specialty());
                List<String> matches = byIdentity.getOrDefault(identity, List.of());
                if (matches.size() > 1) throw new ClinicException("invalidInput", "Ambiguous professional identity; CSV has no license number");
                String id;
                if (matches.isEmpty()) {
                    id = db.nextId("HealthcareProfessionals", "professionalID", "PRO");
                    insertProfessional(id, row.firstName(), row.lastName(), row.title(), ensureSpecialty(row.specialty()),
                            IMPORT_LICENSE_PREFIX + id, "other");
                    byIdentity.put(identity, List.of(id));
                    created++;
                } else id = matches.get(0);
                checkOverlap(id, row.date(), row.start(), row.end());
                insertSlot(id, null, row.date(), row.start(), row.end());
            } catch (ClinicException e) {
                throw new ClinicException("importRejected", "CSV record " + record + " [" + e.code() + "]: " + e.getMessage());
            }
        }
        return new ImportResult(created, rows.size());
    }
    PreparedAvailabilityExport exportAvailability(Path path) {
        try {
            Path target = ExportFile.destination(path, ".csv");
            db.protectDestination(target);
            List<AvailabilitySlot> slots = slots();
            String content = csv.format(slots, professionals());
            return new PreparedAvailabilityExport(slots.size(), new AvailabilityPublication(target, new AvailabilityCsvContent(content)));
        } catch (IOException | ClinicException e) {
            throw new ClinicException("exportFailed", "Choose a writable availability CSV destination that is not a database, and verify profiles are complete");
        }
    }

    Referral issueReferral(Session session, String patientId, ReferralType kind, String target,
                           String reason, Integer priority) {
        String issuer = referralIssuer(session);
        if (patients.findPatient(patientId).isEmpty()) throw new ClinicException("notFound", "Patient not found: " + patientId);
        if (kind == null) throw new ClinicException("invalidInput", "Referral target kind is required");
        reason = text(reason, "Clinical reason");
        if (priority != null && priority <= 0) throw new ClinicException("invalidInput", "Referral priority must be positive");
        String targetProfessional = null, targetSpecialty = null;
        if (kind == ReferralType.SPECIALTY) targetSpecialty = specialtyId(target);
        else {
            targetProfessional = professional(text(target, "Target professional ID")).id();
        }
        String id = db.nextId("Referrals", "referralID", "R");
        db.exec("""
                INSERT INTO Referrals (referralID,patientID,referringProfessionalID,requestedProfessionalID,requestedSpecialtyID,issueDate,clinicalReason,active)
                VALUES (?,?,?,?,?,?,?,1)
                """, id, patientId, issuer, targetProfessional, targetSpecialty, LocalDate.now(clock).toString(), reason);
        if (priority != null) db.exec("INSERT INTO ReferralPriorities (referralID, priority) VALUES (?,?)", id, priority);
        return new Referral(id, kind, true);
    }
    ReferralChange updateReferralStatus(Session session, String id, boolean active) {
        String issuer = referralIssuer(session);
        Db.Row row = required(db.rows("SELECT patientID, referringProfessionalID, referralType FROM Referrals WHERE referralID=?", id), "Referral", id);
        if (!issuer.equals(row.text("referringProfessionalID")))
            throw new ClinicException("accessDenied", "Only the referring professional can change referral status");
        db.exec("UPDATE Referrals SET active=? WHERE referralID=?", active ? 1 : 0, id);
        return new ReferralChange(row.text("patientID"), new Referral(id, ReferralType.valueOf(row.text("referralType")), active));
    }
    private String referralIssuer(Session session) {
        if (session == null || session.role() != Role.HEALTHCARE_PROFESSIONAL || session.actorId() == null
                || db.rows("SELECT 1 FROM HealthcareProfessionals WHERE professionalID = ?", session.actorId()).isEmpty())
            throw new ClinicException("accessDenied", "A registered healthcare professional is required to manage referrals");
        return session.actorId();
    }
    private static Db.Row required(List<Db.Row> rows, String kind, String id) {
        if (rows.isEmpty()) throw new ClinicException("notFound", kind + " not found: " + id);
        return rows.get(0);
    }
}
