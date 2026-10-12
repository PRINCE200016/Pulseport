package com.pulseport.report;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.PageSize;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Streaming PDF report (OpenPDF): A4 landscape, the heading, then one table whose header repeats on
 * every page and whose finished rows are written out every {@link #FLUSH_EVERY} rows. All text goes
 * through {@link PdfFonts} so Devanagari names are embedded and shaped (D20). Page numbers at the foot.
 */
public class PdfReportSheet implements ReportSheet {

    static final int FLUSH_EVERY = 100;
    private static final float BODY_SIZE = 7.5f;
    private static final Color BRAND = new Color(0x0D, 0x4A, 0x5E);
    private static final Color MUTED = new Color(0x55, 0x55, 0x55);
    private static final Color RULE = new Color(0xDD, 0xE3, 0xE6);
    private static final Locale INDIA = Locale.forLanguageTag("en-IN");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final PdfFonts fonts;
    private final Document document;
    private final List<Column> columns;
    private final PdfPTable table;
    private int rows;

    public PdfReportSheet(OutputStream out, PdfFonts fonts, Heading heading, List<Column> columns) {
        this.fonts = fonts;
        this.columns = columns;
        this.document = new Document(PageSize.A4.rotate(), 28, 28, 28, 36);
        PdfWriter writer = PdfWriter.getInstance(document, out);
        writer.setCloseStream(false);
        writer.setPageEvent(new PdfPageEventHelper() {
            @Override
            public void onEndPage(PdfWriter w, Document d) {
                ColumnText.showTextAligned(w.getDirectContent(), Element.ALIGN_RIGHT,
                        fonts.phrase("Page " + w.getPageNumber(), BODY_SIZE, false, MUTED), d.right(), d.bottom() - 18, 0);
            }
        });
        document.addTitle(heading.title());
        document.addCreator("PulsePort");
        document.open();
        document.add(fonts.paragraph(heading.gymName(), 14, true, Color.BLACK));
        document.add(fonts.paragraph(heading.title(), 11, true, BRAND));
        for (String line : heading.details()) {
            document.add(fonts.paragraph(line, 8, false, MUTED));
        }

        float[] widths = new float[columns.size()];
        for (int c = 0; c < columns.size(); c++) {
            widths[c] = (float) columns.get(c).width();
        }
        table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingBefore(8);
        table.setHeaderRows(1);
        table.setComplete(false);
        for (Column column : columns) {
            PdfPCell cell = cell(column.title(), true, column.kind());
            cell.setBackgroundColor(BRAND);
            table.addCell(cell);
        }
    }

    @Override
    public void row(List<?> values) throws IOException {
        for (int c = 0; c < columns.size(); c++) {
            table.addCell(cell(text(values.get(c), columns.get(c).kind()), false, columns.get(c).kind()));
        }
        if (++rows % FLUSH_EVERY == 0) {
            add();
        }
    }

    @Override
    public void close() throws IOException {
        if (rows == 0) {
            PdfPCell empty = cell("No data for these filters.", false, Kind.TEXT);
            empty.setColspan(columns.size());
            table.addCell(empty);
        }
        table.setComplete(true);
        add();
        document.close();
    }

    private void add() throws IOException {
        try {
            document.add(table);
        } catch (DocumentException e) {
            throw new IOException("Cannot write the PDF report", e);
        }
    }

    private PdfPCell cell(String text, boolean header, Kind kind) {
        PdfPCell cell = new PdfPCell(fonts.phrase(text == null ? "" : text, BODY_SIZE, header, header ? Color.WHITE : Color.BLACK));
        cell.setPadding(3);
        cell.setPaddingBottom(4);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(RULE);
        boolean number = kind == Kind.INTEGER || kind == Kind.DECIMAL || kind == Kind.MONEY;
        cell.setHorizontalAlignment(number ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        return cell;
    }

    static String text(Object value, Kind kind) {
        if (value == null) {
            return null;
        }
        return switch (kind) {
            case TEXT -> String.valueOf(value);
            case DATE -> DATE.format((LocalDate) value);
            case INTEGER -> NumberFormat.getIntegerInstance(INDIA).format(value);
            case DECIMAL -> {
                NumberFormat format = NumberFormat.getNumberInstance(INDIA);
                format.setMinimumFractionDigits(1);
                format.setMaximumFractionDigits(1);
                yield format.format(value);
            }
            case MONEY -> {
                NumberFormat format = NumberFormat.getNumberInstance(INDIA);
                format.setMinimumFractionDigits(2);
                format.setMaximumFractionDigits(2);
                yield "₹" + format.format((BigDecimal) value);
            }
        };
    }
}
