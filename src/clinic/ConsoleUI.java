package clinic;

import clinic.Domain.Role;
import clinic.Domain.Session;
import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Prompts are immediate. Business results are shown only after the command commits. */
final class ConsoleUI {
    private final BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    private final PrintStream out = System.out;
    private final StringBuilder response = new StringBuilder();
    private String actor = "staff";
    private String patient;
    private String appointment;
    private ExportFile.Publication deferred;

    String ask(String prompt) throws IOException {
        out.print(prompt + ": "); out.flush();
        String line = input.readLine();
        if (line == null) throw new EOFException();
        return line.strip();
    }
    int integer(String prompt) throws IOException { return Integer.parseInt(ask(prompt)); }
    LocalDate date(String prompt) throws IOException { return LocalDate.parse(ask(prompt)); }
    boolean yesNo(String prompt) throws IOException {
        return switch (ask(prompt).toLowerCase(Locale.ROOT)) {
            case "y", "yes" -> true;
            case "n", "no" -> false;
            default -> throw new IllegalArgumentException("Expected y or n");
        };
    }
    Session staffSession() throws IOException { return session("Simulated administrative staff ID", Role.ADMINISTRATIVE_STAFF); }
    Session professionalSession() throws IOException { return session("Simulated healthcare professional ID", Role.HEALTHCARE_PROFESSIONAL); }
    Session offeringViewerSession() throws IOException {
        actor = ""; // The default actor is not a submitted identity for this command.
        return switch (ask("Simulated viewer role (staff/professional)").toLowerCase(Locale.ROOT)) {
            case "staff" -> staffSession();
            case "professional" -> professionalSession();
            default -> throw new ClinicException("accessDenied", "Choose a simulated staff or professional role");
        };
    }
    private Session session(String prompt, Role role) throws IOException {
        actor = ask(prompt);
        return new Session(actor, role);
    }
    String patientIdentity() throws IOException {
        actor = ask("Simulated patient ID (your own ID)");
        return patient = Domain.text(actor, "Patient ID");
    }
    String patientId() throws IOException { return patient = ask("Patient ID"); }
    String appointmentId() throws IOException { return appointment = ask("Appointment ID"); }
    String actor() { return actor.isBlank() ? null : actor; }
    void patient(String id) { patient = id; }
    String patient() { return patient; }
    void appointment(String id) { appointment = id; }
    String appointment() { return appointment; }
    void deferOutput(ExportFile.Publication output) { deferred = output; }
    boolean hasDeferredOutput() { return deferred != null; }
    void publishDeferredOutput() throws IOException { if (deferred != null) deferred.publish(); }
    void reset() {
        response.setLength(0);
        actor = "staff";
        patient = appointment = null;
        deferred = null;
    }
    void println(Object value) { response.append(value).append('\n'); }
    void printList(List<?> rows) { if (rows.isEmpty()) println("(none)"); else rows.forEach(this::println); }
    void publish() { out.print(response); out.flush(); }
}
