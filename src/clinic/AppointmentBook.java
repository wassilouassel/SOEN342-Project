package clinic;

import clinic.Domain.*;
import java.time.*;
import java.util.*;
import static clinic.Domain.text;

/** Scheduling ledger. All mutations participate in the caller's command transaction. */
final class AppointmentBook {
    private static final ZoneId CLINIC_ZONE = ClinicSystem.CLINIC_ZONE;
    private static final String ENTRY_SQL = """
        SELECT e.*, w.professionalID, w.fromDate, w.toDate, w.referralID, w.priorityRank
        FROM WaitingListEntries e JOIN WaitingListPreferences w USING(entryID)
        """;
    private final Db db;
    private final Clock clock;
    private final AvailabilityCatalog catalog;
    private final PatientCatalog patients;

    AppointmentBook(Db db, Clock clock, AvailabilityCatalog catalog, PatientCatalog patients) {
        this.db = db;
        this.clock = clock;
        this.catalog = catalog;
        this.patients = patients;
    }

    record Resource(String id, String type, String name, String status, String roleType) {}
    record WaitingListEntry(String id, String patientId, String serviceId, String professionalId, String specialtyId,
                            LocalDate from, LocalDate to, String referralId, int priorityRank, String status) {}
    record Cancellation(String appointmentId, String patientId, AppointmentStatus status,
                        String releasedSlotId, List<WaitingListEntry> eligibleEntries) {}
    record WaitingListContact(String entryId, String slotId, String patientId, String outcome, Appointment appointment) {}
    private record Opening(AvailabilitySlot slot, String specialtyId, String status) {}
    private record Allocation(Opening opening, LocalDateTime end, List<String> resources) {}

    private static ClinicException error(String code, String message) { return new ClinicException(code, message); }
    private static String optional(String value) { return value == null || value.isBlank() ? null : value.strip(); }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), CLINIC_ZONE); }
    private Db.Row row(String description, String sql, Object... args) {
        List<Db.Row> result = db.rows(sql, args);
        if (result.isEmpty()) throw error("notFound", description + " not found");
        return result.get(0);
    }
    private void patient(String id) {
        patients.patient(text(id, "Patient ID"));
    }
    private MedicalService service(String id) {
        return catalog.service(text(id, "Service ID"));
    }
    private String specialty(String name) {
        return optional(name) == null ? null : catalog.specialtyId(name);
    }
    private Db.Row professional(String id) {
        return row("Clinic professional", """
                SELECT specialtyID FROM HealthcareProfessionals WHERE professionalID = ? AND discriminatorType = 'CLINIC'
                """, id);
    }
    private static Appointment appointment(Db.Row r) {
        String arrival = r.text("arrivalTime");
        return new Appointment(r.text("appointmentID"), r.text("patientID"), r.text("serviceID"),
                r.text("professionalID"), r.text("location"), r.text("slotID"), LocalDateTime.parse(r.text("dateTime")),
                LocalDateTime.parse(r.text("endTime")), AppointmentStatus.valueOf(r.text("status").toUpperCase(Locale.ROOT)),
                r.text("requestedBy"), RequestChannel.valueOf(r.text("channel")), r.text("referralID"),
                arrival == null ? null : LocalDateTime.parse(arrival), r.text("staffActorID"), r.text("notes"));
    }
    private Appointment find(String id) {
        return appointment(row("Appointment", """
                SELECT a.appointmentID, a.patientID, a.serviceID, a.professionalID, a.location, a.slotID,
                       a.dateTime, a.endTime, a.status, a.requestedBy, a.channel, a.referralID, a.arrivalTime, ar.staffActorID, a.notes
                FROM Appointments a LEFT JOIN AppointmentArrivals ar USING (appointmentID) WHERE a.appointmentID = ?
                """, text(id, "Appointment ID")));
    }
    private static final String OPENING_SQL = """
        SELECT s.*, p.specialtyID FROM AvailabilitySlots s
        JOIN HealthcareProfessionals p USING(professionalID) WHERE p.discriminatorType = 'CLINIC'
        """;
    private static Opening opening(Db.Row r) {
        LocalDate d = LocalDate.parse(r.text("slotDate"));
        return new Opening(new AvailabilitySlot(r.text("slotID"), r.text("professionalID"),
                d.atTime(LocalTime.parse(r.text("startTime"))), d.atTime(LocalTime.parse(r.text("endTime")))),
                r.text("specialtyID"), r.text("status"));
    }
    private Opening opening(String slotId) {
        return opening(row("Availability slot", OPENING_SQL + " AND s.slotID = ?", text(slotId, "Slot ID")));
    }
    private static void range(LocalDate from, LocalDate to) {
        if ((from == null) != (to == null) || (from != null && (from.getYear() < 1 || to.getYear() > 9999 || from.isAfter(to))))
            throw error("invalidInput", "Supply an ordered inclusive date range or omit both bounds");
    }
    List<AvailabilitySlot> searchAvailability(String serviceId, String professionalId, String specialtyName,
                                              LocalDate from, LocalDate to) {
        if (from == null || to == null) throw error("invalidInput", "Date range is required");
        range(from, to);
        MedicalService service = service(serviceId);
        String pro = optional(professionalId);
        if (pro != null) professional(pro);
        return openings(service, pro, specialty(specialtyName), from, to).stream().map(Opening::slot).toList();
    }
    private List<Opening> openings(MedicalService service, String professionalId, String specialtyId,
                                   LocalDate from, LocalDate to) {
        String lower = (from == null ? now().toLocalDate() : from).toString();
        return db.rows(OPENING_SQL + """
                 AND s.status = 'available' AND s.slotDate >= ? AND (? IS NULL OR s.slotDate <= ?)
                 AND (? IS NULL OR s.professionalID = ?) AND (? IS NULL OR p.specialtyID = ?)
                 ORDER BY s.slotDate, s.startTime, s.slotID
                """, lower, to == null ? null : to.toString(), to == null ? null : to.toString(),
                professionalId, professionalId, specialtyId, specialtyId).stream().map(AppointmentBook::opening)
                .filter(o -> eligible(() -> allocate(o, service, null, null))).toList();
    }
    private static boolean eligible(Runnable check) {
        try { check.run(); return true; }
        catch (ClinicException e) {
            return switch (e.code()) {
                case "slotUnavailable", "resourceUnavailable", "referralRequired", "referralInvalid" -> false;
                default -> throw e;
            };
        }
    }
    private static boolean unambiguous(LocalDateTime start, LocalDateTime end) {
        var rules = CLINIC_ZONE.getRules();
        var first = rules.getValidOffsets(start);
        var last = rules.getValidOffsets(end);
        return first.size() == 1 && first.equals(last);
    }
    private Allocation allocate(Opening o, MedicalService service, String patient, String replacing) {
        AvailabilitySlot s = o.slot();
        LocalDateTime start = s.start(), end = start.plusMinutes(service.durationMinutes());
        String startText = Db.dateTime(start), endText = Db.dateTime(end);
        if (o.status().equals("blocked") || (o.status().equals("booked") && replacing == null)
                || end.isAfter(s.end()) || !unambiguous(start, s.end()) || !unambiguous(start, end)
                || !start.atZone(CLINIC_ZONE).toInstant().isAfter(clock.instant())
                || !db.rows("""
                    SELECT 1 FROM Appointments WHERE status <> 'cancelled' AND appointmentID IS NOT ?
                    AND (slotID = ? OR (dateTime < ? AND endTime > ? AND (professionalID = ? OR patientID = ?))) LIMIT 1
                    """, replacing, s.id(), endText, startText, s.professionalId(), patient).isEmpty())
            throw error("slotUnavailable", "Full slot, professional, or patient is unavailable");
        List<String> resources = new ArrayList<>();
        for (Db.Row r : db.rows("""
                SELECT r.resourceID, r.status, req.quantityRequired, EXISTS (
                    SELECT 1 FROM AppointmentResources ar JOIN Appointments a USING(appointmentID)
                    WHERE ar.resourceID = r.resourceID AND a.appointmentID IS NOT ? AND a.status <> 'cancelled'
                    AND a.dateTime < ? AND a.endTime > ?
                ) AS conflict
                FROM ServiceResourceRequirements req JOIN Resources r USING(resourceID) WHERE req.serviceID = ?
                ORDER BY r.resourceID
                """, replacing, endText, startText, service.id())) {
            if (!"available".equals(r.text("status")) || r.integer("quantityRequired") != 1 || r.integer("conflict") != 0)
                throw error("resourceUnavailable", "A required resource cannot be allocated");
            resources.add(r.text("resourceID"));
        }
        return new Allocation(o, end, resources);
    }
    private Db.Row referral(String id, String patient) {
        List<Db.Row> rows = db.rows("SELECT requestedProfessionalID, requestedSpecialtyID FROM Referrals WHERE referralID = ? AND patientID = ? AND active = 1", id, patient);
        if (rows.isEmpty()) throw error("referralInvalid", "Referral must be active and belong to the patient");
        return rows.get(0);
    }
    private void checkReferral(String id, String patient, MedicalService service, Opening o) {
        if (id == null) {
            if (service.requiresReferral()) throw error("referralRequired", "This service requires a referral");
            return;
        }
        Db.Row r = referral(id, patient);
        if (!o.slot().professionalId().equals(r.text("requestedProfessionalID"))
                && (o.specialtyId() == null || !o.specialtyId().equals(r.text("requestedSpecialtyID"))))
            throw error("referralInvalid", "Referral does not target this professional or specialty");
    }
    Appointment requestAppointment(String patientId, String serviceId, String slotId, RequestChannel channel, String referralId) {
        return requestAppointment(patientId, serviceId, slotId, channel, referralId, null);
    }
    Appointment requestAppointment(Session session, String patientId, String serviceId, String slotId,
                                   RequestChannel channel, String referralId, String entryId) {
        staff(session);
        return requestAppointment(patientId, serviceId, slotId, channel, referralId, entryId);
    }
    private Appointment requestAppointment(String patientId, String serviceId, String slotId, RequestChannel channel,
                                           String referralId, String entryId) {
        return request(patientId, serviceId, slotId, channel, referralId, entryId, "staff");
    }
    Appointment requestOwnAppointment(String actor, String serviceId, String slotId, RequestChannel channel, String referralId) {
        return request(actor, serviceId, slotId, channel, referralId, null, "patient");
    }
    private Appointment request(String patientId, String serviceId, String slotId, RequestChannel channel,
                                String referralId, String entryId, String requestedBy) {
        patient(patientId);
        MedicalService service = service(serviceId);
        Opening o = opening(slotId);
        entryId = optional(entryId);
        referralId = optional(referralId);
        if (entryId != null) {
            WaitingListEntry w = entry(entryId);
            if (referralId == null) referralId = w.referralId();
            if (!w.patientId().equals(patientId) || !matches(w, serviceId, o)
                    || (w.referralId() != null && !w.referralId().equals(referralId)))
                throw error("invalidInput", "Waiting-list entry does not match this booking");
        }
        Allocation a = allocate(o, service, patientId, null);
        checkReferral(referralId, patientId, service, o);
        String id = db.nextId("Appointments", "appointmentID", "A");
        db.exec("""
                INSERT INTO Appointments(appointmentID,patientID,serviceID,professionalID,slotID,referralID,
                location,dateTime,endTime,status,requestedBy,channel) VALUES(?,?,?,?,?,?,?,?,?,'requested',?,?)
                """, id, patientId, service.id(), o.slot().professionalId(), o.slot().id(), referralId, ClinicSystem.LOCATION,
                Db.dateTime(o.slot().start()), Db.dateTime(a.end()), requestedBy, channel.name());
        reserve(id, a);
        if (entryId != null) {
            db.exec("INSERT INTO AppointmentWaitlistFills VALUES(?,?)", id, entryId);
            db.exec("UPDATE WaitingListEntries SET status = 'accepted', offeredSlotID = ? WHERE entryID = ?", o.slot().id(), entryId);
        }
        return find(id);
    }
    private void reserve(String id, Allocation a) {
        for (String resource : a.resources()) db.exec("INSERT INTO AppointmentResources VALUES(?,?)", id, resource);
        String slotId = a.opening().slot().id();
        db.exec("UPDATE AvailabilitySlots SET status = 'booked' WHERE slotID = ?", slotId);
        db.exec("UPDATE WaitingListRounds SET closed = 1 WHERE slotID = ? AND closed = 0", slotId);
    }
    private void releaseSlot(String slotId) {
        db.exec("""
                UPDATE AvailabilitySlots SET status = 'available' WHERE slotID = ? AND status = 'booked'
                AND NOT EXISTS (SELECT 1 FROM Appointments WHERE slotID = ? AND status <> 'cancelled')
                """, slotId, slotId);
    }
    private static void staff(Session session) {
        if (session == null || session.role() != Role.ADMINISTRATIVE_STAFF
                || session.actorId() == null || session.actorId().isBlank())
            throw error("accessDenied", "Administrative staff required");
    }
    Appointment confirmAppointment(Session actor, String id) {
        staff(actor);
        Appointment a = find(id);
        if ((a.status() != AppointmentStatus.REQUESTED && a.status() != AppointmentStatus.RESCHEDULED)
                || opening(a.slotId()).status().equals("blocked"))
            throw error("invalidState", "Only a requested or rescheduled appointment with a reservation can be confirmed");
        db.exec("UPDATE Appointments SET status = 'confirmed' WHERE appointmentID = ?", id);
        db.exec("UPDATE AvailabilitySlots SET status = 'booked' WHERE slotID = ?", a.slotId());
        return find(id);
    }
    private static void reschedulable(Appointment a) {
        if (a.status() == AppointmentStatus.CANCELLED || a.status() == AppointmentStatus.COMPLETED || a.arrivalTime() != null)
            throw error("invalidState", "Appointment is cancelled, completed, or already checked in");
    }
    Appointment rescheduleAppointment(Session actor, String id, String slotId) {
        staff(actor);
        Appointment old = find(id);
        reschedulable(old);
        MedicalService s = service(old.serviceId());
        Opening o = opening(slotId);
        Allocation a = allocate(o, s, old.patientId(), id);
        checkReferral(old.referralId(), old.patientId(), s, o);
        db.exec("DELETE FROM AppointmentResources WHERE appointmentID = ?", id);
        db.exec("""
                UPDATE Appointments SET slotID = ?, professionalID = ?, dateTime = ?, endTime = ?, status = 'rescheduled'
                WHERE appointmentID = ?
                """, o.slot().id(), o.slot().professionalId(), Db.dateTime(o.slot().start()), Db.dateTime(a.end()), id);
        releaseSlot(old.slotId());
        reserve(id, a);
        return find(id);
    }

    Resource manageResource(Session actor, String id, String type, String name, String status, String roleType) {
        staff(actor);
        id = optional(id);
        name = text(name, "Resource name");
        type = text(type, "Resource type").toUpperCase(Locale.ROOT);
        status = text(status, "Status").toLowerCase(Locale.ROOT);
        roleType = optional(roleType);
        if (!Set.of("EQUIPMENT", "ROOM", "STAFF_ROLE").contains(type)
                || !Set.of("available", "in_use", "maintenance").contains(status)
                || (type.equals("STAFF_ROLE") ? !"nurse".equals(roleType) && !"medical_assistant".equals(roleType) : roleType != null))
            throw error("invalidInput", "Invalid resource type, status or staff role");
        if (id == null) {
            id = db.nextId("Resources", "resourceID", "RES");
            db.exec("INSERT INTO Resources(resourceID,resourceType,name,status,roleType) VALUES(?,?,?,?,?)", id, type, name, status, roleType);
        } else {
            Db.Row old = row("Resource", "SELECT * FROM Resources WHERE resourceID = ?", id);
            boolean identityChanged = !type.equals(old.text("resourceType")) || !Objects.equals(roleType, old.text("roleType"));
            if ((identityChanged || !status.equals("available")) && !db.rows("""
                    SELECT 1 FROM AppointmentResources ar JOIN Appointments a USING(appointmentID)
                    WHERE ar.resourceID = ? AND a.status NOT IN ('cancelled','completed') AND a.endTime > ? LIMIT 1
                    """, id, Db.dateTime(now())).isEmpty())
                throw error("invalidState", "Change would invalidate a resource commitment");
            db.exec("UPDATE Resources SET resourceType = ?, name = ?, status = ?, roleType = ? WHERE resourceID = ?",
                    type, name, status, roleType, id);
        }
        return new Resource(id, type, name, status, roleType);
    }
    void requireResource(Session actor, String serviceId, String resourceId, int quantity) {
        staff(actor);
        service(serviceId);
        row("Resource", "SELECT resourceID FROM Resources WHERE resourceID = ?", resourceId);
        if (quantity < 0 || quantity > 1) throw error("invalidInput", "Concrete resources support only 0 (remove) or 1 (require)");
        if (quantity == 0) db.exec("DELETE FROM ServiceResourceRequirements WHERE serviceID = ? AND resourceID = ?", serviceId, resourceId);
        else db.exec("""
                INSERT INTO ServiceResourceRequirements VALUES(?,?,1)
                ON CONFLICT(serviceID,resourceID) DO UPDATE SET quantityRequired = 1
                """, serviceId, resourceId);
    }

    private static LocalDate date(String value) { return value == null ? null : LocalDate.parse(value); }
    private static WaitingListEntry entry(Db.Row r) {
        return new WaitingListEntry(r.text("entryID"), r.text("patientID"), r.text("serviceID"), r.text("professionalID"),
                r.text("targetSpecialtyID"), date(r.text("fromDate")), date(r.text("toDate")), r.text("referralID"),
                r.integer("priorityRank"), r.text("status"));
    }
    private WaitingListEntry entry(String id) { return entry(row("Waiting-list entry", ENTRY_SQL + " WHERE e.entryID = ?", id)); }
    WaitingListEntry joinWaitingList(Session actor, String patient, String service, String professional, String specialty,
                                     LocalDate from, LocalDate to, String referral) {
        staff(actor);
        return joinOwnWaitingList(patient, service, professional, specialty, from, to, referral);
    }
    WaitingListEntry joinOwnWaitingList(String patient, String serviceId, String professional, String specialtyName,
                                        LocalDate from, LocalDate to, String referralId) {
        patient(patient);
        MedicalService service = service(serviceId);
        professional = optional(professional);
        String specialtyId = specialty(specialtyName);
        referralId = optional(referralId);
        range(from, to);
        if (professional == null && specialtyId == null && from == null)
            throw error("invalidInput", "At least one preference is required");
        String proSpecialty = professional == null ? null : professional(professional).text("specialtyID");
        if (professional != null && specialtyId != null && !specialtyId.equals(proSpecialty))
            throw error("invalidInput", "Professional and specialty preferences conflict");
        if (referralId != null) {
            Db.Row r = referral(referralId, patient);
            String targetPro = r.text("requestedProfessionalID"), targetSpec = r.text("requestedSpecialtyID");
            if ((targetPro != null && professional != null && !targetPro.equals(professional))
                    || (targetPro != null && specialtyId != null && !specialtyId.equals(professional(targetPro).text("specialtyID")))
                    || (targetSpec != null && specialtyId != null && !targetSpec.equals(specialtyId))
                    || (targetSpec != null && professional != null && !targetSpec.equals(proSpecialty)))
                throw error("referralInvalid", "Referral conflicts with waiting-list preferences");
        }
        String requestedReferral = referralId;
        if (openings(service, professional, specialtyId, from, to).stream().anyMatch(o -> eligible(() -> {
            allocate(o, service, patient, null);
            // A required referral may be obtained later; an explicitly linked one narrows matches.
            if (requestedReferral != null) checkReferral(requestedReferral, patient, service, o);
        }))) throw error("availabilityExists", "An opening already matches these preferences");
        String id = db.nextId("WaitingListEntries", "entryID", "W");
        db.exec("""
                INSERT INTO WaitingListEntries(entryID,patientID,serviceID,targetSpecialtyID,status,createdAt)
                VALUES(?,?,?,?,'waiting',?)
                """, id, patient, serviceId, specialtyId, Db.dateTime(now()));
        db.exec("INSERT INTO WaitingListPreferences(entryID,professionalID,fromDate,toDate,referralID) VALUES(?,?,?,?,?)",
                id, professional, from == null ? null : from.toString(), to == null ? null : to.toString(), referralId);
        return entry(id);
    }
    private static boolean active(WaitingListEntry w) {
        return Set.of("waiting", "offered", "declined").contains(w.status());
    }
    private static boolean matches(WaitingListEntry w, String serviceId, Opening o) {
        LocalDate day = o.slot().start().toLocalDate();
        return active(w) && w.serviceId().equals(serviceId)
                && (w.professionalId() == null || w.professionalId().equals(o.slot().professionalId()))
                && (w.specialtyId() == null || w.specialtyId().equals(o.specialtyId()))
                && (w.from() == null || (!day.isBefore(w.from()) && !day.isAfter(w.to())));
    }
    WaitingListEntry changeWaitingListPriority(Session actor, String id, int rank) {
        staff(actor);
        if (!active(entry(id))) throw error("invalidState", "Entry is no longer eligible");
        if (rank <= 0) throw error("invalidInput", "Rank must be positive");
        db.exec("UPDATE WaitingListPreferences SET priorityRank = ? WHERE entryID = ?", rank, id);
        return entry(id);
    }
    WaitingListEntry removeWaitingListEntry(Session actor, String id) {
        staff(actor);
        if (!active(entry(id))) throw error("invalidState", "Entry is no longer eligible");
        db.exec("UPDATE WaitingListEntries SET status = 'removed' WHERE entryID = ?", id);
        return entry(id);
    }
    private List<WaitingListEntry> candidates(MedicalService service, Opening o) {
        return db.rows(ENTRY_SQL + " WHERE e.serviceID = ? ORDER BY w.priorityRank, e.createdAt, e.entryID", service.id())
                .stream().map(AppointmentBook::entry).filter(w -> matches(w, service.id(), o))
                .filter(w -> eligible(() -> {
                    allocate(o, service, w.patientId(), null);
                    offerReferral(w, service, o);
                })).toList();
    }
    private String offerReferral(WaitingListEntry w, MedicalService service, Opening opening) {
        String id = w.referralId();
        if (id == null && service.requiresReferral()) {
            List<Db.Row> matches = db.rows("""
                    SELECT referralID FROM Referrals WHERE patientID = ? AND active = 1
                    AND (requestedProfessionalID = ? OR requestedSpecialtyID = ?) ORDER BY referralID LIMIT 1
                    """, w.patientId(), opening.slot().professionalId(), opening.specialtyId());
            if (!matches.isEmpty()) id = matches.get(0).text("referralID");
        }
        checkReferral(id, w.patientId(), service, opening);
        return id;
    }
    Cancellation cancelAppointment(Session actor, String id) {
        staff(actor);
        return cancel(find(id), true);
    }
    Cancellation cancelOwnAppointment(String actor, String id) {
        patient(actor);
        Appointment a = find(id);
        if (!a.patientId().equals(actor)) throw error("accessDenied", "Patients can cancel only their own appointments");
        return cancel(a, false);
    }
    private Cancellation cancel(Appointment a, boolean staff) {
        if (a.status() == AppointmentStatus.CANCELLED || a.status() == AppointmentStatus.COMPLETED)
            throw error("invalidState", "Appointment is cancelled or completed");
        db.exec("UPDATE Appointments SET status = 'cancelled' WHERE appointmentID = ?", a.id());
        db.exec("DELETE FROM AppointmentResources WHERE appointmentID = ?", a.id());
        releaseSlot(a.slotId());
        db.exec("INSERT INTO WaitingListRounds(cancelledAppointmentID,slotID) VALUES(?,?)", a.id(), a.slotId());
        return new Cancellation(a.id(), a.patientId(), AppointmentStatus.CANCELLED,
                staff ? a.slotId() : null, staff ? candidates(service(a.serviceId()), opening(a.slotId())) : List.of());
    }
    WaitingListContact contactWaitingList(Session actor, String action, String entryId, String slotId) {
        staff(actor);
        Db.Row round = row("Cancellation round", """
                SELECT cancelledAppointmentID, closed FROM WaitingListRounds WHERE slotID = ? ORDER BY roundID DESC LIMIT 1
                """, slotId);
        String roundId = round.text("cancelledAppointmentID");
        if (round.integer("closed") != 0)
            throw error("slotUnavailable", "The released slot was booked and this offer round ended");
        MedicalService service = service(find(roundId).serviceId());
        Opening o = opening(slotId);
        WaitingListEntry entry = entry(entryId);
        List<Db.Row> existing = db.rows("SELECT * FROM WaitingListContacts WHERE cancelledAppointmentID = ? AND entryID = ?",
                roundId, entryId);
        switch (action) {
            case "OFFER" -> {
                allocate(o, service, null, null);
                List<WaitingListEntry> uncontacted = candidates(service, o).stream().filter(w -> db.rows("""
                        SELECT 1 FROM WaitingListContacts WHERE cancelledAppointmentID = ? AND entryID = ?
                        """, roundId, w.id()).isEmpty()).toList();
                if (uncontacted.isEmpty() || uncontacted.stream().noneMatch(w -> w.id().equals(entryId)
                        && w.priorityRank() == uncontacted.get(0).priorityRank()))
                    throw error("invalidState", "Select a highest-priority eligible uncontacted entry");
                db.exec("INSERT INTO WaitingListContacts VALUES(?,?,'offered')", roundId, entryId);
                return new WaitingListContact(entryId, slotId, entry.patientId(), "offered", null);
            }
            case "DECLINE", "ACCEPT" -> {
                if (existing.isEmpty() || !"offered".equals(existing.get(0).text("outcome")) || !active(entry))
                    throw error("invalidState", "Entry must have an outstanding offer in this round");
                boolean accept = action.equals("ACCEPT");
                Appointment a = accept ? requestAppointment(entry.patientId(), service.id(), slotId, RequestChannel.PHONE,
                        offerReferral(entry, service, o), entryId) : null;
                String outcome = accept ? "accepted" : "declined";
                db.exec("UPDATE WaitingListContacts SET outcome = ? WHERE cancelledAppointmentID = ? AND entryID = ?", outcome, roundId, entryId);
                return new WaitingListContact(entryId, slotId, entry.patientId(), outcome, a);
            }
            default -> throw error("invalidInput", "Expected OFFER, DECLINE, or ACCEPT");
        }
    }
}
