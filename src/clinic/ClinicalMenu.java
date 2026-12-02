package clinic;

import java.io.IOException;

/** CLI adapter for scheduling check-in and professional clinical operations. */
final class ClinicalMenu {
    private ClinicalMenu() {}

    static void run(int choice, ConsoleUI ui, ClinicSystem system) throws IOException {
        var records = system.records;
        switch (choice) {
            case 13 -> ui.printList(records.searchAppointment(ui.staffSession(), ui.patientId(),
                    ui.date("Clinic date (YYYY-MM-DD)")));
            case 14 -> ui.println(records.registerArrival(ui.staffSession(), ui.appointmentId()));
            case 15 -> ui.println(records.recordConsultation(ui.professionalSession(), ui.appointmentId(),
                    ui.ask("Observations (optional)"), ui.ask("Diagnoses (optional)"),
                    ui.ask("Treatment recommendations (optional)"), ui.ask("Follow-up requirements (optional)"),
                    ui.ask("Additional appointment notes (optional)")));
            case 16 -> ui.println(records.viewClinicalRecord(ui.professionalSession(), ui.patientId()));
            case 17 -> ui.println(records.requestFollowUp(ui.professionalSession(), ui.ask("Consultation ID"),
                    ui.ask("Service ID"), ui.ask("Slot ID from availability search"), ui.ask("Referral ID (blank if none)")));
            default -> throw new IllegalArgumentException("Not a clinical menu choice");
        }
    }
}
