package clinic;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;

/** Publishes a complete file without overwriting a SQLite database. */
final class ExportFile {
    private static final byte[] SQLITE_HEADER = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);

    @FunctionalInterface
    interface Content { void write(BufferedWriter output) throws IOException; }

    @FunctionalInterface
    interface Publication { void publish() throws IOException; }

    private ExportFile() {}

    static Path destination(Path output, String suffix) throws IOException {
        if (output == null || output.getFileName() == null
                || !output.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(suffix))
            throw new ClinicException("invalidInput", "Choose a " + suffix + " export destination");
        Path target = output.toAbsolutePath();
        // Resolve parent symlinks and '..' the same way for validation and publication.
        target = target.getParent().toRealPath().resolve(target.getFileName());
        checkExisting(target);
        return target;
    }

    static void replace(Path target, Content content) throws IOException {
        checkExisting(target);
        Path temporary = Files.createTempFile(target.getParent(), ".clinic-export-", ".tmp");
        try {
            try (BufferedWriter output = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                content.write(output);
            }
            checkExisting(target);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void checkExisting(Path target) throws IOException {
        if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Destination must be a regular file, not a symlink or directory");
        try (var input = Files.newInputStream(target, LinkOption.NOFOLLOW_LINKS)) {
            if (Arrays.equals(input.readNBytes(SQLITE_HEADER.length), SQLITE_HEADER))
                throw new IOException("Destination is a SQLite database");
        }
    }
}
