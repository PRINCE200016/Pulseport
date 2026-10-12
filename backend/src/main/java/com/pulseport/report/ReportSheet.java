package com.pulseport.report;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;

/**
 * A report table written row by row straight to the response (M6.1): nothing but the current rows
 * is held in memory. {@link #close()} finishes the file; it does not close the output stream.
 */
public interface ReportSheet extends Closeable {

    /** How a column's values are typed in the spreadsheet and aligned in the PDF. */
    enum Kind { TEXT, INTEGER, DECIMAL, DATE, MONEY }

    /** @param width spreadsheet column width in characters, also the relative PDF column width */
    record Column(String title, Kind kind, double width) {}

    /** Title block of a report: gym name, report title and the filters it was made with. */
    record Heading(String gymName, String title, List<String> details) {}

    /** One row; {@code values} line up with the columns, null leaves the cell empty. */
    void row(List<?> values) throws IOException;
}
