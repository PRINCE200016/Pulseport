package com.pulseport.report;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.pulseport.membership.ReceiptPdf;
import com.pulseport.report.MonthlyReportService.BranchLine;
import com.pulseport.report.MonthlyReportService.Report;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The owner's monthly report (D84) on A4, in English or Hindi, in the embedded Noto fonts of
 * {@link PdfFonts} (D20). Expenses and profit appear only when expenses were recorded in the month.
 */
@Component
@RequiredArgsConstructor
public class MonthlyReportPdf {

    private static final Color HARBOUR = new Color(0x0D, 0x4A, 0x5E);
    private static final Color MUTED = new Color(0x5B, 0x6B, 0x72);
    private static final Color LINE = new Color(0xDC, 0xE3, 0xE6);

    private static final Map<String, String> EN = Map.ofEntries(
            Map.entry("title", "Monthly report"), Map.entry("money", "Money"), Map.entry("collected", "Collected"),
            Map.entry("memberships", "Memberships"), Map.entry("pt", "Personal training"), Map.entry("sales", "Sales"),
            Map.entry("expenses", "Expenses"), Map.entry("profit", "Profit (collected - expenses)"),
            Map.entry("members", "Members"), Map.entry("newMembers", "New members"), Map.entry("active", "Active members today"),
            Map.entry("renewals", "Renewals"), Map.entry("due", "Memberships that ended"), Map.entry("done", "Renewed"),
            Map.entry("notDone", "Not renewed yet"), Map.entry("attendance", "Attendance"), Map.entry("visits", "Visits"),
            Map.entry("visitors", "Members who came"), Map.entry("branches", "Branches"), Map.entry("branch", "Branch"),
            Map.entry("note", "Amounts are as recorded by staff, by the day recorded; cancelled ones are left out. "
                    + "Turn this email off in Settings."));
    private static final Map<String, String> HI = Map.ofEntries(
            Map.entry("title", "मासिक रिपोर्ट"), Map.entry("money", "पैसा"), Map.entry("collected", "कुल वसूली"),
            Map.entry("memberships", "सदस्यता"), Map.entry("pt", "पर्सनल ट्रेनिंग"), Map.entry("sales", "बिक्री"),
            Map.entry("expenses", "खर्च"), Map.entry("profit", "मुनाफ़ा (वसूली - खर्च)"),
            Map.entry("members", "सदस्य"), Map.entry("newMembers", "नए सदस्य"), Map.entry("active", "आज सक्रिय सदस्य"),
            Map.entry("renewals", "रिन्यूअल"), Map.entry("due", "जिनकी सदस्यता ख़त्म हुई"), Map.entry("done", "रिन्यू हुए"),
            Map.entry("notDone", "अभी रिन्यू नहीं हुए"), Map.entry("attendance", "हाज़िरी"), Map.entry("visits", "विज़िट"),
            Map.entry("visitors", "आने वाले सदस्य"), Map.entry("branches", "ब्रांच"), Map.entry("branch", "ब्रांच"),
            Map.entry("note", "राशि वैसी है जैसी स्टाफ़ ने दर्ज की, दर्ज करने के दिन के हिसाब से; रद्द की गई शामिल नहीं। "
                    + "यह ईमेल सेटिंग्स में बंद कर सकते हैं।"));

    private final PdfFonts fonts;

    /** "October 2026" or "अक्टूबर 2026". */
    public static String monthLabel(YearMonth month, String lang) {
        return DateTimeFormatter.ofPattern("MMMM yyyy", "hi".equals(lang) ? Locale.forLanguageTag("hi-IN") : Locale.ENGLISH).format(month);
    }

    public byte[] render(Report r, String lang) {
        Map<String, String> t = "hi".equals(lang) ? HI : EN;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 40, 40);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle(t.get("title") + " " + r.month());
            document.addCreator("SYNO");
            document.open();
            document.add(fonts.paragraph(r.gymName(), 18, true, HARBOUR));
            document.add(fonts.paragraph(t.get("title") + " · " + monthLabel(r.month(), lang), 12, false, MUTED));

            section(document, t.get("money"));
            PdfPTable money = facts();
            row(money, t.get("collected"), ReceiptPdf.rupees(r.money().total()), true);
            row(money, t.get("memberships"), ReceiptPdf.rupees(r.money().memberships()), false);
            row(money, t.get("pt"), ReceiptPdf.rupees(r.money().pt()), false);
            row(money, t.get("sales"), String.valueOf(r.money().sales()), false);
            if (r.hasExpenses()) {
                row(money, t.get("expenses"), ReceiptPdf.rupees(r.money().expenses()), false);
                row(money, t.get("profit"), ReceiptPdf.rupees(r.money().profit()), true);
            }
            document.add(money);

            section(document, t.get("members"));
            PdfPTable members = facts();
            row(members, t.get("newMembers"), String.valueOf(r.newMembers()), true);
            row(members, t.get("active"), String.valueOf(r.activeMembers()), false);
            document.add(members);

            section(document, t.get("renewals"));
            PdfPTable renewals = facts();
            row(renewals, t.get("due"), String.valueOf(r.renewalsDue()), false);
            row(renewals, t.get("done"), String.valueOf(r.renewalsDone()), true);
            row(renewals, t.get("notDone"), String.valueOf(Math.max(0, r.renewalsDue() - r.renewalsDone())), false);
            document.add(renewals);

            section(document, t.get("attendance"));
            PdfPTable attendance = facts();
            row(attendance, t.get("visits"), String.valueOf(r.visits()), true);
            row(attendance, t.get("visitors"), String.valueOf(r.visitingMembers()), false);
            document.add(attendance);

            if (r.branches().size() > 1) {
                section(document, t.get("branches"));
                List<String> headers = new ArrayList<>(List.of(t.get("branch"), t.get("collected")));
                if (r.hasExpenses()) headers.add(t.get("expenses"));
                headers.addAll(List.of(t.get("visits"), t.get("newMembers")));
                PdfPTable table = new PdfPTable(headers.size());
                table.setWidthPercentage(100);
                headers.forEach(h -> table.addCell(cell(h, 9, true, MUTED)));
                for (BranchLine b : r.branches()) {
                    table.addCell(cell(b.name(), 10, true, Color.BLACK));
                    table.addCell(cell(ReceiptPdf.rupees(b.collected()), 10, false, Color.BLACK));
                    if (r.hasExpenses()) table.addCell(cell(ReceiptPdf.rupees(b.expenses()), 10, false, Color.BLACK));
                    table.addCell(cell(String.valueOf(b.visits()), 10, false, Color.BLACK));
                    table.addCell(cell(String.valueOf(b.newMembers()), 10, false, Color.BLACK));
                }
                document.add(table);
            }

            Paragraph note = fonts.paragraph(t.get("note"), 8, false, MUTED);
            note.setSpacingBefore(20);
            document.add(note);
            document.add(fonts.paragraph("SYNO", 8, false, MUTED));
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to build the monthly report", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return out.toByteArray();
    }

    private void section(Document document, String title) throws DocumentException {
        Paragraph p = fonts.paragraph(title, 12, true, HARBOUR);
        p.setSpacingBefore(16);
        p.setSpacingAfter(4);
        document.add(p);
    }

    private static PdfPTable facts() {
        PdfPTable table = new PdfPTable(new float[] {2f, 1.3f});
        table.setWidthPercentage(100);
        return table;
    }

    private void row(PdfPTable table, String label, String value, boolean bold) {
        table.addCell(cell(label, 10, false, MUTED));
        table.addCell(cell(value, 11, bold, Color.BLACK));
    }

    private PdfPCell cell(String text, float size, boolean bold, Color color) {
        PdfPCell c = new PdfPCell(fonts.phrase(text, size, bold, color));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINE);
        c.setPaddingTop(5);
        c.setPaddingBottom(5);
        return c;
    }
}
