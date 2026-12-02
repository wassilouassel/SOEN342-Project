package clinic;

import clinic.Domain.Patient;
import java.time.LocalDate;
import java.util.*;
import static clinic.Domain.text;

/** Patient registration and lookup. Called only while the façade monitor is held. */
final class PatientCatalog {
    private final Map<String, Patient> patients = new LinkedHashMap<>();

    Patient registerPatient(String first, String last, LocalDate birth, String phone, String insurance, LocalDate today) {
        first = text(first, "First name"); last = text(last, "Last name");
        phone = text(phone, "Phone"); insurance = insurance == null ? "" : insurance.strip();
        if (birth == null || birth.isAfter(today))
            throw new ClinicException("invalidInput", "Birth date must not be in the future");
        for (Patient patient : patients.values()) {
            if (!insurance.isEmpty() && patient.insuranceNumber().equalsIgnoreCase(insurance))
                throw new ClinicException("duplicatePatient", "Insurance number already registered as " + patient.id());
        }
        Patient patient = new Patient("P" + (patients.size() + 1), first, last, birth, phone, insurance);
        patients.put(patient.id(), patient);
        return patient;
    }

    Patient find(String id) {
        Patient patient = patients.get(id);
        if (patient == null) throw new ClinicException("notFound", "Patient not found: " + id);
        return patient;
    }

    List<Patient> patients() { return List.copyOf(patients.values()); }

    /** Simplified O01: one nonblank query matches name fragments, or exact ID/phone/insurance. */
    List<Patient> searchPatient(String query) {
        String q = text(query, "Patient query").toLowerCase(Locale.ROOT);
        return patients.values().stream().filter(p -> p.id().equalsIgnoreCase(q)
                || (p.firstName() + " " + p.lastName()).toLowerCase(Locale.ROOT).contains(q)
                || p.phoneNumber().equalsIgnoreCase(q) || p.insuranceNumber().equalsIgnoreCase(q)).toList();
    }
}
