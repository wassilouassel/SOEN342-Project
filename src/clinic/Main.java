package clinic;

import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;

/** Terminal presentation and transaction boundary. No patient data is printed before commit. */
public final class Main {
    private final ClinicSystem system;
    private final ConsoleUI ui = new ConsoleUI();
    private static final String[] OPERATIONS = {
        "exit", "registerPatient", "registerService", "registerProfessional", "makeAvailability", "importAvailability",
        "exportAvailability", "searchPatient", "searchAvailability", "requestAppointment", "showState", "issueReferral",
        "confirmAppointment", "searchAppointment", "registerArrival", "recordConsultation", "viewClinicalRecord",
        "requestFollowUp", "exportAppointmentsToICal", "", "updatePatientRegistration", "updateProfessionalProfile",
        "viewProfessionalAvailability", "updateReferralStatus", "manageResource", "setResourceRequirement",
        "joinWaitingList", "changeWaitingListPriority", "removeWaitingListEntry", "cancelAppointment",
        "offerWaitingListSlot", "rescheduleAppointment", "requestAppointment", "cancelAppointment", "joinWaitingList", "registerExternalProfessional"
    };
    private static final String MENU = """
        1 Register patient       2 Register service       3 Register professional
        4 Make availability      5 Import availability CSV   6 Export availability CSV
        7 Search patient         8 Search openings        9 Request appointment
        10 Show counts          11 Issue referral        12 Confirm appointment
        13 Search appointments  14 Register arrival      15 Close consultation with notes
        16 View clinical record 17 Request follow-up     18 Export appointments to iCalendar
        20 Update patient       21 Update professional   22 View professional availability
        23 Update referral      24 Manage resource       25 Set service resource requirement
        26 Join waiting list    27 Change priority       28 Remove waiting-list entry
        29 Cancel appointment   30 Manage slot offer     31 Reschedule appointment
        32 Patient booking      33 Patient cancellation  34 Patient waiting-list request
        35 Register external referral issuer
        0 Exit""";
    private Main(ClinicSystem system) { this.system = system; }

    public static void main(String[] args) {
        Path path = Path.of("clinic.sqlite");
        Clock clock = Clock.system(ClinicSystem.CLINIC_ZONE);
        try {
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--db" -> { if (++i == args.length) throw new IllegalArgumentException("Missing database path"); path = Path.of(args[i]); }
                    case "--clock" -> {
                        if (++i == args.length) throw new IllegalArgumentException("Missing ISO instant");
                        clock = Clock.fixed(Instant.parse(args[i]), ClinicSystem.CLINIC_ZONE);
                    }
                    case "--help" -> { System.out.println("Usage: scripts/run.sh [--db FILE] [--clock ISO_INSTANT]"); return; }
                    default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
                }
            }
            try (var persistence = new SqliteClinicPersistence(path, Path.of(System.getProperty("clinic.schemaDir", "database")))) {
                new Main(new ClinicSystem(persistence, clock)).run();
            }
        } catch (Exception e) {
            System.err.println("Clinic stopped: " + e.getMessage()); System.exit(1);
        }
    }

    private void run() throws IOException {
        System.out.println("Appointment Tracking | Main clinic | America/Toronto | local SQLite");
        System.out.println("Training system: roles are simulated. Use synthetic data only.\n" + MENU);
        while (true) {
            ui.reset();
            int choice;
            try { choice = ui.integer("Choice (99 lists commands)"); }
            catch (EOFException e) { break; }
            catch (NumberFormatException e) { System.out.println("Choose a listed number."); continue; }
            if (choice == 0) break;
            if (choice == 99) { System.out.println(MENU); continue; }
            if (choice < 0 || choice >= OPERATIONS.length || OPERATIONS[choice].isEmpty()) {
                System.out.println("Choose a listed number."); continue;
            }
            system.persistence.begin();
            try {
                dispatch(choice);
                if (ui.hasDeferredOutput()) {
                    // Record authorization and preparation, not physical delivery. No file is
                    // created before this audit and any newly allocated UIDs commit.
                    system.audit.record(ui.actor(), OPERATIONS[choice] + ".prepare", "SUCCESS", null, ui.patient(), ui.appointment());
                } else if (choice != 8 && choice != 7 && !(choice >= 13 && choice <= 17)) {
                    system.audit.record(ui.actor(), OPERATIONS[choice], "SUCCESS", null, ui.patient(), ui.appointment());
                }
                system.persistence.commit();
            } catch (EOFException e) {
                system.persistence.rollback(); break;
            } catch (IOException | RuntimeException e) {
                system.persistence.rollback();
                reject(choice, e);
                continue;
            }
            try {
                ui.publishDeferredOutput();
            } catch (IOException e) {
                // An export delivery failure does not undo the committed preparation audit.
                reject(choice, new ClinicException("exportFailed", "Could not write the export destination"));
                continue;
            }
            ui.publish();
        }
        System.out.println("Goodbye. Committed data retained.");
    }

    private void reject(int choice, Exception error) {
        String code = error instanceof ClinicException ce ? ce.code()
                : error instanceof IOException ? "fileError"
                : error instanceof IllegalArgumentException || error instanceof DateTimeException ? "invalidInput" : "systemError";
        system.persistence.begin();
        try {
            // The submitted identities are not assumed to exist. Resolve links without
            // inserting or divulging any data from a rejected command.
            system.audit.reject(ui.actor(), OPERATIONS[choice], code, ui.patient(), ui.appointment());
            system.persistence.commit();
        } catch (RuntimeException auditFailure) {
            system.persistence.rollback();
            throw new ClinicException("auditUnavailable", "Unable to record command outcome");
        }
        // Enum and date parser messages can echo arbitrary input; never repeat it.
        String message = error instanceof IllegalArgumentException || error instanceof DateTimeException
                ? "Check the requested format and allowed values" : error.getMessage();
        System.out.println("Rejected [" + code + "]: " + message);
    }

    private void dispatch(int choice) throws IOException {
        switch (choice) {
            case 1,2,3,4,5,6,7,8,11,20,21,22,23,35 -> DirectoryMenu.run(choice, ui, system);
            case 9,12,24,25,26,27,28,29,30,31,32,33,34 -> SchedulingMenu.run(choice, ui, system);
            case 13,14,15,16,17 -> ClinicalMenu.run(choice, ui, system);
            case 18 -> CalendarMenu.run(choice, ui, system);
            case 10 -> {
                // The general scheduling console never dumps clinical records or registration details.
                for (String table : new String[]{"Patients", "HealthcareProfessionals", "MedicalServices", "AvailabilitySlots", "Appointments", "WaitingListEntries"})
                    ui.println(table + ": " + system.db.rows("SELECT count(*) AS n FROM " + table).get(0).integer("n"));
            }
            default -> throw new IllegalArgumentException("Unknown command");
        }
    }
}
