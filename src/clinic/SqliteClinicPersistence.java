package clinic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Opens one clinic database and installs its schema without resetting existing data. */
public final class SqliteClinicPersistence implements ClinicPersistence {
    private final Connection connection;
    private final Db db;
    private boolean active;
    private boolean locked;

    public SqliteClinicPersistence(Path dbFile, Path databaseDir) {
        try {
            Properties settings = new Properties();
            settings.setProperty("busy_timeout", "10000");
            settings.setProperty("foreign_keys", "true");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath().toUri(), settings);
        } catch (java.sql.SQLException e) {
            throw new Db.Failure("Could not open clinic database", e);
        }
        db = new Db(connection, this::acquireWriter);
        try {
            initialize(databaseDir);
        } catch (RuntimeException e) {
            try { close(); } catch (RuntimeException closeFailure) { e.addSuppressed(closeFailure); }
            throw e;
        }
    }

    private void initialize(Path directory) {
        try {
            String base = Files.readString(directory.resolve("schema.sql"))
                    // The standalone base script owns its own transaction. Here initialization
                    // owns it, including the base validation and all additive extensions.
                    .replaceFirst("(?m)^PRAGMA foreign_keys = ON;\\s*\\R", "")
                    .replaceFirst("(?m)^BEGIN;\\s*\\R", "")
                    .replaceFirst("(?m)^COMMIT;\\s*\\z", "");
            begin();
            Map<String, String> existing = schema(db);
            if (existing.isEmpty()) {
                executeScript(connection, base);
            } else {
                // Compare SQLite's stored definitions with the authoritative script. A partial
                // or incompatible database is rejected instead of silently patched or reset.
                try (Connection reference = DriverManager.getConnection("jdbc:sqlite::memory:")) {
                    executeScript(reference, base);
                    if (!existing.entrySet().containsAll(schema(new Db(reference)).entrySet())) {
                        throw new Db.Failure("Incompatible clinic database schema", null);
                    }
                }
            }
            for (Path extension : extensions(directory.resolve("extensions"))) {
                executeScript(connection, Files.readString(extension));
            }
            commit();
        } catch (IOException | java.sql.SQLException e) {
            throw new Db.Failure("Could not initialize clinic database", e);
        }
    }

    private static Map<String, String> schema(Db db) {
        Map<String, String> objects = new TreeMap<>();
        for (Db.Row row : db.rows("SELECT type, name, sql FROM sqlite_schema WHERE name NOT GLOB 'sqlite_*'")) {
            objects.put(row.text("type") + ":" + row.text("name"), row.text("sql"));
        }
        return objects;
    }

    private static List<Path> extensions(Path path) throws IOException {
        if (Files.notExists(path)) return List.of();
        try (var files = Files.list(path)) {
            return files.filter(file -> Files.isRegularFile(file) && file.getFileName().toString().endsWith(".sql"))
                    .sorted(Comparator.comparing(file -> file.getFileName().toString())).toList();
        }
    }

    private static void executeScript(Connection connection, String source) throws java.sql.SQLException {
        try (var statement = connection.createStatement()) {
            // Xerial routes executeLargeUpdate through sqlite3_exec, which parses whole
            // scripts, including trigger bodies and semicolons in comments and strings.
            statement.executeLargeUpdate(source);
        }
    }

    @Override public Db db() { return db; }

    @Override public void begin() {
        if (active) throw new IllegalStateException("A clinic transaction is already active");
        active = true;
    }

    /** Prompting is not a database operation. Lock before the first read so validations and writes share a snapshot. */
    private void acquireWriter() {
        if (!active) throw new IllegalStateException("A transaction is required");
        if (!locked) {
            transaction("BEGIN IMMEDIATE");
            locked = true;
        }
    }

    @Override public void commit() {
        if (!active) throw new IllegalStateException("No active clinic transaction");
        if (locked) transaction("COMMIT");
        locked = false;
        active = false;
    }

    @Override public void rollback() {
        if (!active) return;
        if (locked) transaction("ROLLBACK");
        locked = false;
        active = false;
    }

    private void transaction(String command) {
        try {
            executeScript(connection, command);
        } catch (java.sql.SQLException e) {
            throw new Db.Failure("Database transaction failed: " + command, e);
        }
    }

    @Override public void close() {
        // Closing the SQLite connection rolls back any unfinished transaction.
        try {
            connection.close();
        } catch (java.sql.SQLException e) {
            throw new Db.Failure("Could not close clinic database", e);
        } finally {
            active = false;
        }
    }
}
