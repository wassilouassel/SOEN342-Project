package clinic;

import clinic.Domain.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.*;
import java.util.*;

/** Terminal prompts for registration, availability definitions, lookup and referrals. */
final class DirectoryMenu {
    private DirectoryMenu() {}

    static void run(int choice, ConsoleUI ui, ClinicSystem system) throws IOException {
        PatientCatalog patients = system.patients;
        AvailabilityCatalog catalog = system.catalog;
        switch (choice) {
            case 1, 20 -> patient(choice == 20, ui, patients);
            case 2 -> ui.println(catalog.registerService(ui.ask("Service name"), ui.integer("Duration minutes"),
                    ui.yesNo("Requires referral (y/n)")));
            case 3, 21 -> professional(choice == 21, ui, catalog);
            case 4 -> createAvailability(ui, catalog);
            case 5 -> {
                ImportResult result = catalog.importAvailability(Path.of(ui.ask("Import CSV path")));
                ui.println(result);
                if (result.professionalsCreated() > 0)
                    ui.println("New profiles use synthetic CSV-IMPORT identifiers, not verified licenses.");
            }
            case 6 -> {
                var prepared = catalog.exportAvailability(Path.of(ui.ask("Export .csv path (existing CSV replaced)")));
                ui.deferOutput(prepared.publication());
                ui.println("Exported " + prepared.slots() + " availability slots; no bookings or patient data exported.");
            }
            case 7 -> {
                var matches = patients.searchPatient(ui.staffSession(), ui.ask("First name fragment (optional)"),
                        ui.ask("Last name fragment (optional)"), optionalDate(ui.ask("Birth date YYYY-MM-DD (optional)")),
                        ui.ask("Phone (optional)"), ui.ask("Insurance number (optional)"));
                if (matches.isEmpty()) system.audit.record(ui.actor(), "searchPatient", "SUCCESS", null, null, null);
                for (var match : matches) system.audit.record(ui.actor(), "searchPatient", "SUCCESS", null, match.id(), null);
                ui.printList(matches);
            }
            case 8 -> {
                ui.printList(system.book.searchAvailability(ui.ask("Service ID"),
                        ui.ask("Professional ID (optional)"), ui.ask("Specialty name (optional)"),
                        ui.date("From date inclusive (YYYY-MM-DD)"), ui.date("To date inclusive (YYYY-MM-DD)")));
                ui.println("Advisory only; patient conflict and referral are checked at booking.");
            }
            case 11 -> {
                Session issuer = ui.professionalSession();
                String patient = ui.patientId();
                ReferralType target = ReferralType.valueOf(ui.ask("Referral target type (SPECIALTY or PROFESSIONAL)").toUpperCase(Locale.ROOT));
                String requested = ui.ask(target == ReferralType.SPECIALTY ? "Target specialty name" : "Target professional ID");
                String reason = ui.ask("Clinical reason");
                String priority = ui.ask("Referral priority (positive integer; blank if none)");
                var referral = catalog.issueReferral(issuer, patient, target, requested, reason,
                        priority.isEmpty() ? null : Integer.valueOf(priority));
                ui.patient(patient);
                ui.println(referral);
            }
            case 22 -> ui.printList(catalog.viewOfferings(ui.offeringViewerSession(), ui.ask("Professional ID"),
                    ui.date("From date inclusive (YYYY-MM-DD)"), ui.date("To date inclusive (YYYY-MM-DD)")));
            case 23 -> {
                var result = catalog.updateReferralStatus(ui.professionalSession(), ui.ask("Referral ID"), ui.yesNo("Active (y/n)"));
                ui.patient(result.patientId());
                ui.println(result.status());
            }
            case 35 -> ui.println("Registered external referral issuer: " + catalog.registerExternalProfessional(
                    ui.ask("First name"), ui.ask("Last name"), ui.ask("License number"), ui.ask("Professional type")));
            default -> throw new IllegalArgumentException("Not a directory command: " + choice);
        }
    }

    private static LocalDate optionalDate(String input) { return input.isBlank() ? null : LocalDate.parse(input); }

    private static void patient(boolean update, ConsoleUI ui, PatientCatalog patients) throws IOException {
        String id = update ? ui.patientId() : null;
        String first = ui.ask("First name"), last = ui.ask("Last name");
        LocalDate birth = ui.date("Date of birth (YYYY-MM-DD)");
        String phone = ui.ask("Phone"), insurance = ui.ask("Insurance/RAMQ number (blank if none)"), coverage = ui.ask("Coverage type (RAMQ/private)");
        var saved = update ? patients.updatePatient(id, first, last, birth, phone, insurance, coverage)
                : patients.registerPatient(first, last, birth, phone, insurance, coverage);
        ui.patient(saved.id());
        ui.println(saved);
    }

    private static void professional(boolean update, ConsoleUI ui, AvailabilityCatalog catalog) throws IOException {
        String id = update ? ui.ask("Professional ID") : null;
        String first = ui.ask("First name"), last = ui.ask("Last name"), title = ui.ask("Title");
        String specialty = ui.ask("Specialty name"), license = ui.ask("License number");
        String type = ui.ask("Professional type (family_physician, specialist_physician, nurse, other)");
        ui.println(update ? catalog.updateProfessional(id, first, last, title, specialty, license, type)
                : catalog.registerProfessional(first, last, title, specialty, license, type));
    }

    private static void createAvailability(ConsoleUI ui, AvailabilityCatalog catalog) throws IOException {
        String professional = ui.ask("Professional ID");
        LocalDate from = ui.date("From date inclusive (YYYY-MM-DD)"), to = ui.date("To date inclusive (YYYY-MM-DD)");
        Recurrence recurrence = Recurrence.valueOf(ui.ask("Recurrence WEEKLY or MONTHLY").toUpperCase(Locale.ROOT));
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        Integer dayOfMonth = null;
        if (recurrence == Recurrence.WEEKLY) {
            for (String day : ui.ask("Weekdays, comma-separated (MONDAY,TUESDAY,...)").split(",", -1))
                days.add(DayOfWeek.valueOf(day.strip().toUpperCase(Locale.ROOT)));
        } else dayOfMonth = ui.integer("Day of month 1–31 (missing days skipped)");
        LocalTime start = LocalTime.parse(ui.ask("Start time (HH:MM)")), end = LocalTime.parse(ui.ask("End time (HH:MM)"));
        var created = catalog.makeAvailability(new Schedule(professional, from, to, recurrence, days, dayOfMonth,
                start, end, ui.integer("Slot duration minutes (must divide time window)")));
        ui.println("Created schedule " + created.scheduleId() + " and " + created.slots().size() + " slots atomically.");
        ui.printList(created.slots());
    }
}
