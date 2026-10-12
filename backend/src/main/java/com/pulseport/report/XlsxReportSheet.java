package com.pulseport.report;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Streaming XLSX report (FastExcel, D31): a "Report" sheet with a bold header row frozen at the top
 * and typed cells (dates, whole numbers, decimals, rupee amounts), flushed to the stream every
 * {@link #FLUSH_EVERY} rows; then an "About" sheet with the gym, report and filters.
 */
public class XlsxReportSheet implements ReportSheet {

    static final int FLUSH_EVERY = 200;
    static final String DATE_FORMAT = "yyyy-mm-dd";
    static final String MONEY_FORMAT = "\"₹\"#,##0.00";

    private final Workbook workbook;
    private final Worksheet sheet;
    private final List<Column> columns;
    private final Heading heading;
    private int nextRow = 1;

    public XlsxReportSheet(OutputStream out, Heading heading, List<Column> columns) {
        this.workbook = new Workbook(out, "PulsePort", "1.0");
        this.sheet = workbook.newWorksheet("Report");
        this.columns = columns;
        this.heading = heading;
        for (int c = 0; c < columns.size(); c++) {
            sheet.value(0, c, columns.get(c).title());
            sheet.style(0, c).bold().set();
            sheet.width(c, columns.get(c).width());
        }
        sheet.freezePane(0, 1);
    }

    @Override
    public void row(List<?> values) throws IOException {
        int r = nextRow++;
        for (int c = 0; c < columns.size(); c++) {
            Object value = values.get(c);
            if (value == null) {
                continue;
            }
            switch (columns.get(c).kind()) {
                case TEXT -> sheet.value(r, c, SpreadsheetText.safe(String.valueOf(value)));
                case DATE -> {
                    sheet.value(r, c, (LocalDate) value);
                    sheet.style(r, c).format(DATE_FORMAT).set();
                }
                case MONEY -> {
                    sheet.value(r, c, (BigDecimal) value);
                    sheet.style(r, c).format(MONEY_FORMAT).set();
                }
                case DECIMAL -> {
                    sheet.value(r, c, (Number) value);
                    sheet.style(r, c).format("0.0").set();
                }
                case INTEGER -> sheet.value(r, c, (Number) value);
            }
        }
        if (r % FLUSH_EVERY == 0) {
            sheet.flush();
        }
    }

    @Override
    public void close() throws IOException {
        sheet.finish();
        Worksheet about = workbook.newWorksheet("About");
        about.value(0, 0, SpreadsheetText.safe(heading.gymName()));
        about.style(0, 0).bold().set();
        about.value(1, 0, heading.title());
        for (int i = 0; i < heading.details().size(); i++) {
            about.value(i + 2, 0, SpreadsheetText.safe(heading.details().get(i)));
        }
        about.width(0, 60);
        about.finish();
        workbook.finish();
    }
}
