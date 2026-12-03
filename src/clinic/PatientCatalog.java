package clinic;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import clinic.Domain.Role;
import clinic.Domain.Session;
import static clinic.Domain.text;

/** Patient identity and registration. Search projects only scheduling-safe fields. */
final class PatientCatalog {
    record Patient(String id, String firstName, String lastName, LocalDate dateOfBirth) {}
    private final Db db;
    private final Clock clock;

    PatientCatalog(Db db, Clock clock) { this.db = db; this.clock = clock; }

    Patient registerPatient(String first, String last, LocalDate birth, String phone, String insurance, String coverage) {
        return save(null, first, last, birth, phone, insurance, coverage);
    }

    Patient updatePatient(String id, String first, String last, LocalDate birth, String phone, String insurance, String coverage) {
        patient(id);
        return save(id, first, last, birth, phone, insurance, coverage);
    }

    private Patient save(String id, String first, String last, LocalDate birth, String phone, String insurance, String coverage) {
        first = text(first, "First name"); last = text(last, "Last name"); phone = text(phone, "Phone");
        insurance = optional(insurance);
        if (birth == null || birth.getYear() < 1 || birth.getYear() > 9999 || birth.isAfter(LocalDate.now(clock)))
            throw new ClinicException("invalidInput", "Birth date must be valid and not in the future");
        coverage = switch (text(coverage, "Coverage type").toLowerCase(Locale.ROOT)) {
            case "ramq" -> "RAMQ";
            case "private" -> "private";
            default -> throw new ClinicException("invalidInput", "Coverage type must be RAMQ or private");
        };
        if (insurance != null && !db.rows("""
                SELECT patientID FROM Patients WHERE insuranceNumber = ? COLLATE NOCASE
                    AND patientID <> coalesce(?, '')
                """, insurance, id).isEmpty())
            throw new ClinicException("duplicatePatient", "Insurance number is already registered");
        if (id == null) {
            id = db.nextId("Patients", "patientID", "P");
            db.exec("""
                    INSERT INTO Patients (patientID, firstName, lastName, dateOfBirth, phoneNumber, insuranceNumber, coverageType)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, id, first, last, birth.toString(), phone, insurance, coverage);
        } else {
            db.exec("""
                    UPDATE Patients SET firstName=?, lastName=?, dateOfBirth=?, phoneNumber=?, insuranceNumber=?, coverageType=?
                    WHERE patientID=?
                    """, first, last, birth.toString(), phone, insurance, coverage, id);
        }
        return new Patient(id, first, last, birth);
    }

    List<Patient> searchPatient(Session session, String first, String last, LocalDate birth, String phone, String insurance) {
        if (session == null || session.role() != Role.ADMINISTRATIVE_STAFF
                || session.actorId() == null || session.actorId().isBlank())
            throw new ClinicException("accessDenied", "Administrative staff required");
        first = optional(first); last = optional(last); phone = optional(phone); insurance = optional(insurance);
        if (first == null && last == null && birth == null && phone == null && insurance == null)
            throw new ClinicException("invalidInput", "Provide at least one patient search criterion");
        if (birth != null && (birth.getYear() < 1 || birth.getYear() > 9999))
            throw new ClinicException("invalidInput", "Provide a valid birth date");
        String date = birth == null ? null : birth.toString();
        String firstFragment = first, lastFragment = last;
        return db.rows("""
                SELECT patientID, firstName, lastName, dateOfBirth FROM Patients
                WHERE (? IS NULL OR dateOfBirth = ?)
                  AND (? IS NULL OR phoneNumber = ?)
                  AND (? IS NULL OR insuranceNumber = ? COLLATE NOCASE)
                ORDER BY lastName, firstName, patientID
                """, date, date, phone, phone, insurance, insurance)
                .stream().filter(row -> containsName(row.text("firstName"), firstFragment)
                        && containsName(row.text("lastName"), lastFragment))
                .map(PatientCatalog::match).toList();
    }

    /** Scheduling-safe lookup shared by every class that needs a known patient. */
    Patient patient(String id) {
        return findPatient(id).orElseThrow(() -> new ClinicException("notFound", "Patient not found"));
    }

    Optional<Patient> findPatient(String id) {
        return db.rows("SELECT patientID, firstName, lastName, dateOfBirth FROM Patients WHERE patientID = ?", id)
                .stream().map(PatientCatalog::match).findFirst();
    }

    private static boolean containsName(String value, String fragment) {
        return fragment == null || value.toLowerCase(Locale.ROOT).contains(fragment.toLowerCase(Locale.ROOT));
    }

    private static Patient match(Db.Row row) {
        return new Patient(row.text("patientID"), row.text("firstName"), row.text("lastName"),
                LocalDate.parse(row.text("dateOfBirth")));
    }

    private static String optional(String value) { return value == null || value.isBlank() ? null : value.strip(); }
}
