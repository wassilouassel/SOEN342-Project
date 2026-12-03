package clinic;

import clinic.Domain.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Locale;

/** Staff scheduling and simulated patient self-service. */
final class SchedulingMenu {
    private SchedulingMenu() {}

    static void run(int choice, ConsoleUI ui, ClinicSystem system) throws IOException {
        AppointmentBook book = system.book;
        switch (choice) {
            case 9 -> {
                Session staff = ui.staffSession();
                String patient = ui.patientId(), service = ui.ask("Service ID"), slot = ui.ask("Slot ID");
                RequestChannel channel = channel(ui);
                String referral = ui.ask("Referral ID (blank if none)");
                String entry = ui.ask("Waiting-list entry ID (blank if none)");
                booked(ui, book.requestAppointment(staff, patient, service, slot, channel, referral, entry));
                if (!entry.isBlank()) ui.println("entryId=" + entry + ", entryStatus=accepted");
            }
            case 12 -> booked(ui, book.confirmAppointment(ui.staffSession(), ui.appointmentId()));
            case 24 -> ui.println(book.manageResource(ui.staffSession(), ui.ask("Resource ID (blank to create)"),
                    ui.ask("Type (EQUIPMENT, ROOM, STAFF_ROLE)"), ui.ask("Resource name"),
                    ui.ask("Status (available, in_use, maintenance)"), ui.ask("Role (nurse or medical_assistant; otherwise blank)")));
            case 25 -> {
                Session staff = ui.staffSession();
                String service = ui.ask("Service ID"), resource = ui.ask("Resource ID");
                int quantity = ui.integer("Quantity (0 remove, 1 require)");
                book.requireResource(staff, service, resource, quantity);
                ui.println("Resource requirement: serviceId=" + service + ", resourceId=" + resource + ", quantity=" + quantity);
            }
            case 26 -> join(ui, book, ui.staffSession(), ui.patientId());
            case 27 -> waiting(ui, book.changeWaitingListPriority(ui.staffSession(), ui.ask("Waiting-list entry ID"),
                    ui.integer("Priority rank (1 highest)")));
            case 28 -> waiting(ui, book.removeWaitingListEntry(ui.staffSession(), ui.ask("Waiting-list entry ID")));
            case 29 -> cancelled(ui, book.cancelAppointment(ui.staffSession(), ui.appointmentId()));
            case 30 -> {
                var offer = book.contactWaitingList(ui.staffSession(), ui.ask("Action (OFFER, DECLINE, ACCEPT)").toUpperCase(Locale.ROOT),
                        ui.ask("Waiting-list entry ID"), ui.ask("Released slot ID"));
                ui.patient(offer.patientId());
                if (offer.appointment() != null) ui.appointment(offer.appointment().id());
                ui.println(offer);
            }
            case 31 -> booked(ui, book.rescheduleAppointment(ui.staffSession(), ui.appointmentId(), ui.ask("Replacement slot ID")));
            case 32 -> booked(ui, book.requestOwnAppointment(ui.patientIdentity(), ui.ask("Service ID"), ui.ask("Slot ID"),
                    channel(ui), ui.ask("Referral ID (blank if none)")));
            case 33 -> cancelled(ui, book.cancelOwnAppointment(ui.patientIdentity(), ui.appointmentId()));
            case 34 -> join(ui, book, null, ui.patientIdentity());
            default -> throw new IllegalArgumentException("Unknown scheduling menu choice: " + choice);
        }
    }

    private static void booked(ConsoleUI ui, Appointment appointment) {
        ui.patient(appointment.patientId());
        ui.appointment(appointment.id());
        ui.println(appointment);
    }

    private static void waiting(ConsoleUI ui, AppointmentBook.WaitEntry entry) {
        ui.patient(entry.patientId());
        ui.println(entry);
    }

    private static void cancelled(ConsoleUI ui, AppointmentBook.Cancellation result) {
        ui.patient(result.patientId());
        ui.println("appointmentId=" + result.appointmentId() + ", status=" + result.status());
        if (result.releasedSlotId() != null) {
            ui.println("Released slot ID: " + result.releasedSlotId());
            ui.println("Eligible entries (highest priority first):");
            ui.printList(result.eligibleEntries());
        }
    }

    private static RequestChannel channel(ConsoleUI ui) throws IOException {
        return RequestChannel.valueOf(ui.ask("Request channel (CLINIC, PHONE)").toUpperCase(Locale.ROOT));
    }

    private static LocalDate optionalDate(ConsoleUI ui, String label) throws IOException {
        String value = ui.ask(label + " (YYYY-MM-DD; blank if none)");
        return value.isBlank() ? null : LocalDate.parse(value);
    }

    private static void join(ConsoleUI ui, AppointmentBook book, Session actor, String patient) throws IOException {
        String service = ui.ask("Service ID"), professional = ui.ask("Professional ID (blank if none)"),
                specialty = ui.ask("Specialty name (blank if none)");
        LocalDate from = optionalDate(ui, "From inclusive"), to = optionalDate(ui, "To inclusive");
        String referral = ui.ask("Referral ID (blank if none)");
        waiting(ui, actor == null ? book.joinOwnWaitingList(patient, service, professional, specialty, from, to, referral)
                : book.joinWaitingList(actor, patient, service, professional, specialty, from, to, referral));
    }
}
