package com.pulseport.datarights;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Reads whole tables for the data exports (M6.2) with plain JDBC: the columns come from the database
 * catalogue (minus {@link TenantTables#SECRET_COLUMNS}), and rows are read in pages of {@link #PAGE_SIZE}
 * by primary key, each page a short query of its own, so a large gym never needs a long transaction
 * or holds more than one page in memory.
 *
 * <p>Table and column names are compile-time constants from {@link TenantTables} and the export
 * services, never request input; they are still checked against a strict pattern before they are
 * put into SQL.</p>
 */
@Component
public class TableReader {

    static final int PAGE_SIZE = 1000;
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_]{1,63}");

    @FunctionalInterface
    public interface RowHandler {
        void row(List<Object> values) throws IOException;
    }

    private final JdbcTemplate jdbc;
    private final Map<String, List<String>> columns = new ConcurrentHashMap<>();

    public TableReader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Exportable columns of the table, in table order. */
    public List<String> columns(String table) {
        return columns.computeIfAbsent(identifier(table), t -> {
            List<String> all = jdbc.queryForList("SELECT column_name FROM information_schema.columns "
                    + "WHERE table_schema = current_schema() AND table_name = ? ORDER BY ordinal_position", String.class, t);
            if (all.isEmpty()) {
                throw new IllegalStateException("Unknown table " + t);
            }
            return all.stream().filter(c -> !TenantTables.SECRET_COLUMNS.contains(c)).toList();
        });
    }

    /**
     * Calls {@code handler} for every row whose {@code filterColumn} equals {@code value}, in key order.
     *
     * @return the number of rows read
     */
    public long forEachRow(String table, String key, String filterColumn, long value, RowHandler handler) throws IOException {
        List<String> cols = columns(table);
        String k = identifier(key);
        String sql = "SELECT " + String.join(", ", cols) + ", " + k + " AS page_key FROM " + identifier(table)
                + " WHERE " + identifier(filterColumn) + " = ? AND " + k + " > ? ORDER BY " + k + " LIMIT " + PAGE_SIZE;
        long count = 0;
        long after = Long.MIN_VALUE;
        while (true) {
            List<Object[]> page = new ArrayList<>(PAGE_SIZE);
            List<Long> keys = new ArrayList<>(PAGE_SIZE);
            jdbc.query(sql, rs -> {
                page.add(values(rs, cols.size()));
                keys.add(rs.getLong("page_key"));
            }, value, after);
            for (Object[] row : page) {
                handler.row(Arrays.asList(row));
            }
            count += page.size();
            if (page.size() < PAGE_SIZE) {
                return count;
            }
            after = keys.getLast();
        }
    }

    /**
     * Calls {@code handler} for every row of a fixed query (a constant of the export services, never
     * request input), streamed row by row; values normalised like table rows. For tables without a
     * member column of their own, such as the parts and exercises of a member's workouts (D91).
     *
     * @return the number of rows read
     */
    public long forEachQueryRow(String sql, int columnCount, RowHandler handler, Object... args) throws IOException {
        long[] count = {0};
        try {
            jdbc.query(sql, rs -> {
                try {
                    handler.row(Arrays.asList(values(rs, columnCount)));
                    count[0]++;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, args);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return count[0];
    }

    private static Object[] values(ResultSet rs, int columnCount) throws SQLException {
        Object[] row = new Object[columnCount];
        for (int i = 0; i < columnCount; i++) {
            row[i] = normalise(rs.getObject(i + 1));
        }
        return row;
    }

    /** JDBC types to plain Java values: Instant, LocalDate, String (json), numbers, booleans, text. */
    static Object normalise(Object value) {
        return switch (value) {
            case null -> null;
            case Timestamp ts -> ts.toInstant();
            case Date date -> date.toLocalDate();
            case Short s -> s.intValue();
            case Number n -> n;
            case Boolean b -> b;
            case String s -> s;
            // jsonb and other driver types: their text form
            default -> value.toString();
        };
    }

    private static String identifier(String name) {
        if (!IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException("Not a plain identifier: " + name);
        }
        return name;
    }
}
