package com.pulseport.datarights;

import com.pulseport.report.SpreadsheetText;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A streaming XLSX workbook of raw tables (data exports, M6.2): one sheet per table with the column
 * names in a bold, frozen first row. Dates are date cells, timestamps ISO-8601 UTC text (unambiguous
 * across time zones), text is formula-safe. A table longer than {@link #MAX_ROWS_PER_SHEET} rows
 * continues on further sheets. {@link #finish()} completes the file without closing the stream.
 */
public class TableWorkbook {

    static final int MAX_ROWS_PER_SHEET = 1_000_000;
    private static final int FLUSH_EVERY = 500;
    private static final int MAX_SHEET_NAME = 31;

    private final Workbook workbook;

    public TableWorkbook(OutputStream out) {
        this.workbook = new Workbook(new NonClosing(out), "PulsePort", "1.0");
    }

    /** Starts a sheet for one table; feed its rows to the returned writer, then call {@link Sheet#finish()}. */
    public Sheet sheet(String name, List<String> columns) {
        return new Sheet(name, columns);
    }

    public void finish() throws IOException {
        workbook.finish();
    }

    public final class Sheet {

        private final String name;
        private final List<String> columns;
        private Worksheet current;
        private int part = 1;
        private int nextRow;

        private Sheet(String name, List<String> columns) {
            this.name = name;
            this.columns = columns;
            start();
        }

        private void start() {
            String title = part == 1 ? name : name + " (" + part + ")";
            current = workbook.newWorksheet(title.length() > MAX_SHEET_NAME ? title.substring(0, MAX_SHEET_NAME) : title);
            for (int c = 0; c < columns.size(); c++) {
                current.value(0, c, columns.get(c));
                current.style(0, c).bold().set();
                current.width(c, Math.max(12, Math.min(40, columns.get(c).length() + 4)));
            }
            current.freezePane(0, 1);
            nextRow = 1;
        }

        public void row(List<Object> values) throws IOException {
            if (nextRow > MAX_ROWS_PER_SHEET) {
                current.finish();
                part++;
                start();
            }
            int r = nextRow++;
            for (int c = 0; c < values.size(); c++) {
                write(r, c, values.get(c));
            }
            if (r % FLUSH_EVERY == 0) {
                current.flush();
            }
        }

        private void write(int r, int c, Object value) {
            switch (value) {
                case null -> { }
                case LocalDate date -> {
                    current.value(r, c, date);
                    current.style(r, c).format("yyyy-mm-dd").set();
                }
                case Instant instant -> current.value(r, c, instant.toString());
                case BigDecimal decimal -> current.value(r, c, decimal);
                case Number number -> current.value(r, c, number);
                case Boolean bool -> current.value(r, c, bool);
                default -> current.value(r, c, SpreadsheetText.safe(String.valueOf(value)));
            }
        }

        public void finish() throws IOException {
            current.finish();
        }
    }

    /** FastExcel finishes the zip it writes; the caller owns (and closes) the underlying stream. */
    private static final class NonClosing extends FilterOutputStream {

        NonClosing(OutputStream out) {
            super(out);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
        }

        @Override
        public void close() throws IOException {
            flush();
        }
    }
}
