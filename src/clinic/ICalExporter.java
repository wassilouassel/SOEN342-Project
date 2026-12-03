package clinic;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

final class ICalExporter implements ICalGateway {
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT)
            .withZone(ZoneOffset.UTC);

    @Override
    public void writeCalendar(List<ICalEventData> events, Instant stamp, Path destination) throws IOException {
        ExportFile.replace(destination, new CalendarContent(events, stamp));
    }

    record CalendarContent(List<ICalEventData> events, Instant stamp) implements ExportFile.Content {
        @Override public void write(BufferedWriter output) throws IOException {
            line(output, "BEGIN:VCALENDAR");
            line(output, "VERSION:2.0");
            line(output, "PRODID:-//Clinic Appointment Tracking//Calendar Export//EN");
            for (ICalEventData event : events) {
                line(output, "BEGIN:VEVENT");
                line(output, "UID:" + text(event.uid()));
                line(output, "DTSTAMP:" + UTC.format(stamp));
                line(output, "DTSTART:" + UTC.format(event.start()));
                line(output, "DTEND:" + UTC.format(event.end()));
                line(output, "SUMMARY:" + text(event.summary()));
                line(output, "END:VEVENT");
            }
            line(output, "END:VCALENDAR");
        }
    }

    private static String text(String value) {
        return value.replace("\\", "\\\\").replace("\r\n", "\n").replace('\r', '\n')
                .replace("\n", "\\n").replace(";", "\\;").replace(",", "\\,")
                .replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "\uFFFD");
    }

    private static void line(Writer output, String content) throws IOException {
        int bytes = 0;
        for (int offset = 0; offset < content.length();) {
            int codePoint = content.codePointAt(offset);
            int width = codePoint <= 0x7F ? 1 : codePoint <= 0x7FF ? 2 : codePoint <= 0xFFFF ? 3 : 4;
            if (bytes + width > 75) {
                output.write("\r\n ");
                bytes = 1;
            }
            output.write(Character.toChars(codePoint));
            bytes += width;
            offset += Character.charCount(codePoint);
        }
        output.write("\r\n");
    }
}
