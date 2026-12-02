package clinic;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

interface ICalGateway {
    void writeCalendar(List<ICalEventData> events, Instant stamp, Path destination) throws IOException;
}
