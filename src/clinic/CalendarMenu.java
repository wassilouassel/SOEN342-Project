package clinic;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;

import static clinic.Domain.Session;

final class CalendarMenu {
    private CalendarMenu() {}

    static void run(int choice, ConsoleUI ui, ClinicSystem system) throws IOException {
        if (choice != 18) throw new IllegalArgumentException("Unknown calendar command");
        Session session = ui.staffSession();
        String kind = ui.ask("Selector kind (PROFESSIONAL, PATIENT, or REFERRAL_TYPE)");
        String value = ui.ask("Selector value (professional ID, patient ID, or SPECIALTY/PROFESSIONAL)");
        if (kind.equalsIgnoreCase("PATIENT")) ui.patient(value);
        String date = ui.ask("Inclusive clinic start date (YYYY-MM-DD, blank for today)");
        String destination = ui.ask("Destination .ics path (atomically replaces existing file)");
        var result = system.exportAppointmentsToICal(session, new ExportSelector(ExportSelector.parseKind(kind), value),
                date.isBlank() ? Optional.empty() : Optional.of(LocalDate.parse(date)),
                destination.isBlank() ? null : Path.of(destination));
        ui.deferOutput(result.publication());
        ui.println("Exported " + result.eventCount() + " appointment(s) to " + result.destination());
    }
}
