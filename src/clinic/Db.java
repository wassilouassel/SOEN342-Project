package clinic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** SQL operations on the connection owned by the persistence adapter. */
public final class Db {
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT);
    private final Connection connection;

    private final Runnable enterTransaction;

    Db(Connection connection) { this(connection, () -> {}); }
    Db(Connection connection, Runnable enterTransaction) {
        this.connection = connection;
        this.enterTransaction = enterTransaction;
    }

    public int exec(String sql, Object... args) {
        enterTransaction.run();
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new Failure("Database update failed", e);
        }
    }

    public List<Row> rows(String sql, Object... args) {
        enterTransaction.run();
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (var result = statement.executeQuery()) {
                var metadata = result.getMetaData();
                List<Row> rows = new ArrayList<>();
                while (result.next()) {
                    Map<String, String> columns = new HashMap<>();
                    for (int i = 1; i <= metadata.getColumnCount(); i++) {
                        columns.put(columnKey(metadata.getColumnLabel(i)), result.getString(i));
                    }
                    rows.add(new Row(columns));
                }
                return List.copyOf(rows);
            }
        } catch (SQLException e) {
            throw new Failure("Database query failed", e);
        }
    }

    /** Allocate within the caller's write transaction; insert before allocating another ID. */
    public String nextId(String table, String column, String prefix) {
        String id = identifier(column);
        String suffix = "substr(" + id + ", ?)";
        int start = prefix.length() + 1;
        String max = rows("SELECT COALESCE(MAX(CAST(" + suffix + " AS INTEGER)), 0) AS lastId"
                        + " FROM " + identifier(table) + " WHERE substr(" + id + ", 1, ?) = ?"
                        + " AND " + suffix + " <> '' AND " + suffix + " NOT GLOB '*[^0-9]*'",
                start, prefix.length(), prefix, start, start).get(0).text("lastId");
        return prefix + Math.incrementExact(Long.parseLong(max));
    }

    /** An export path is user supplied; even a database deliberately named .csv or .ics is never output. */
    public void protectDestination(Path output) {
        if (output == null) throw new ClinicException("invalidInput", "Choose an export destination");
        try {
            var target = output.toAbsolutePath().normalize();
            for (Row db : rows("PRAGMA database_list")) {
                String file = db.text("file");
                if (file == null || file.isEmpty()) continue;
                for (String suffix : List.of("", "-journal", "-wal", "-shm")) {
                    var protectedPath = Path.of(file + suffix).toAbsolutePath().normalize();
                    if (target.equals(protectedPath) || (Files.exists(target)
                            && Files.exists(protectedPath) && Files.isSameFile(target, protectedPath)))
                        throw new ClinicException("invalidInput", "Export destination is the active database or its journal");
                }
            }
        } catch (IOException e) {
            throw new ClinicException("invalidInput", "Cannot verify export destination");
        }
    }

    public static String dateTime(LocalDateTime value) { return DATE_TIME.format(value); }

    private static String identifier(String name) {
        if (!name.matches("[a-zA-Z_][a-zA-Z0-9_]*")) throw new IllegalArgumentException("Invalid SQL identifier");
        return '"' + name + '"';
    }

    private static void bind(PreparedStatement statement, Object[] args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg == null) statement.setNull(i + 1, Types.NULL);
            else if (arg instanceof String text) statement.setString(i + 1, text);
            else if (arg instanceof Integer number) statement.setInt(i + 1, number);
            else throw new IllegalArgumentException("SQL arguments must be strings, integers, or null");
        }
    }

    private static String columnKey(String column) { return column.toLowerCase(Locale.ROOT); }

    public static final class Row {
        private final Map<String, String> columns;

        private Row(Map<String, String> columns) { this.columns = columns; }

        public String text(String column) {
            String key = columnKey(column);
            if (!columns.containsKey(key)) throw new IllegalArgumentException("Unknown column: " + column);
            return columns.get(key);
        }

        public int integer(String column) { return Integer.parseInt(text(column)); }
    }

    public static final class Failure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        Failure(String message, Throwable cause) { super(message, cause); }
    }
}
