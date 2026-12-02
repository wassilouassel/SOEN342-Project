package clinic;

import java.time.Instant;

/** Allowlisted projection; never pass appointments or patient/clinical records to the gateway. */
record ICalEventData(String uid, Instant start, Instant end, String summary) {}
