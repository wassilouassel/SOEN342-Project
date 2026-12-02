package clinic;

import clinic.Domain.*;
import java.util.*;

/** In-memory clinical records, keyed by patient ID. Called only under the façade monitor. */
final class ClinicalRecordCatalog {
    private final Map<String, ClinicalRecord> records = new LinkedHashMap<>();
    private int nextConsultationId = 1;

    void createForPatient(String patientId) {
        records.put(patientId, new ClinicalRecord(patientId, List.of()));
    }

    ClinicalRecord find(String patientId) {
        ClinicalRecord record = records.get(patientId);
        if (record == null) throw new ClinicException("notFound", "Clinical record not found for patient: " + patientId);
        return record;
    }

    /** Store a consultation on the existing record after the façade has validated the workflow. */
    Consultation addConsultation(ClinicalRecord record, String appointmentId, String observations, String diagnoses,
                                 String treatmentRecommendations, String followUpRequirements) {
        Consultation consultation = new Consultation("C" + nextConsultationId, appointmentId, observations, diagnoses,
                treatmentRecommendations, followUpRequirements);
        List<Consultation> consultations = new ArrayList<>(record.consultations());
        consultations.add(consultation);
        records.put(record.patientId(), new ClinicalRecord(record.patientId(), consultations));
        nextConsultationId++;
        return consultation;
    }
}
