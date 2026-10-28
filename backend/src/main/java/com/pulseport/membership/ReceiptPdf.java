package com.pulseport.membership;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.pulseport.report.PdfFonts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The payment receipt of a membership (D70), in English or Hindi, on one A5 page. Text only, in the
 * embedded Noto fonts of {@link PdfFonts}, so Hindi names render. It is a payment receipt and says
 * so: not a GST tax invoice.
 */
@Component
@RequiredArgsConstructor
public class ReceiptPdf {

    private static final Color HARBOUR = new Color(0x0D, 0x4A, 0x5E);
    private static final Color MUTED = new Color(0x5B, 0x6B, 0x72);
    private static final Color LINE = new Color(0xDC, 0xE3, 0xE6);
    private static final Color CANCELLED = new Color(0xC7, 0x25, 0x3E);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private static final Map<String, String> EN = Map.ofEntries(
            Map.entry("title", "PAYMENT RECEIPT"), Map.entry("receiptNo", "Receipt no."), Map.entry("date", "Date"),
            Map.entry("member", "Member"), Map.entry("memberCode", "Member code"), Map.entry("plan", "Plan"),
            Map.entry("period", "Period"), Map.entry("to", "to"), Map.entry("amount", "Amount paid"),
            Map.entry("mode", "Payment mode"), Map.entry("cancelled", "This membership was cancelled."),
            Map.entry("notInvoice", "This is a payment receipt, not a GST tax invoice."),
            Map.entry("CASH", "Cash"), Map.entry("UPI", "UPI"), Map.entry("CARD", "Card"),
            Map.entry("BANK", "Bank transfer"), Map.entry("OTHER", "Other"));
    private static final Map<String, String> HI = Map.ofEntries(
            Map.entry("title", "भुगतान रसीद"), Map.entry("receiptNo", "रसीद संख्या"), Map.entry("date", "दिनांक"),
            Map.entry("member", "सदस्य"), Map.entry("memberCode", "सदस्य कोड"), Map.entry("plan", "प्लान"),
            Map.entry("period", "अवधि"), Map.entry("to", "से"), Map.entry("amount", "भुगतान राशि"),
            Map.entry("mode", "भुगतान का तरीका"), Map.entry("cancelled", "यह सदस्यता रद्द कर दी गई थी।"),
            Map.entry("notInvoice", "यह भुगतान की रसीद है, GST टैक्स इनवॉइस नहीं।"),
            Map.entry("CASH", "नकद"), Map.entry("UPI", "UPI"), Map.entry("CARD", "कार्ड"),
            Map.entry("BANK", "बैंक ट्रांसफ़र"), Map.entry("OTHER", "अन्य"));

    private final PdfFonts fonts;

    /** What the receipt shows. Address and phone lines are skipped when null. */
    public record Data(String gymName, String branchName, String branchAddress, String branchPhone, String receiptNo,
                       LocalDate paidOn, String memberName, String memberCode, String planName, LocalDate startDate,
                       LocalDate endDate, BigDecimal amount, PaymentMode mode, boolean cancelled) {}

    public byte[] render(Data d, String lang) {
        Map<String, String> t = "hi".equals(lang) ? HI : EN;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A5, 32, 32, 32, 32);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle(t.get("title") + " " + d.receiptNo());
            document.addCreator("SYNO");
            document.open();
            document.add(fonts.paragraph(d.gymName(), 16, true, HARBOUR));
            List<String> branch = new ArrayList<>();
            branch.add(d.branchName());
            if (d.branchAddress() != null) branch.add(d.branchAddress());
            if (d.branchPhone() != null) branch.add("+91 " + d.branchPhone());
            document.add(fonts.paragraph(String.join(" · ", branch), 9, false, MUTED));
            Paragraph title = fonts.paragraph(t.get("title"), 13, true, Color.BLACK);
            title.setSpacingBefore(16);
            title.setSpacingAfter(8);
            document.add(title);

            PdfPTable table = new PdfPTable(new float[] {1.3f, 2f});
            table.setWidthPercentage(100);
            row(table, t.get("receiptNo"), d.receiptNo(), true);
            row(table, t.get("date"), DATE.format(d.paidOn()), false);
            row(table, t.get("member"), d.memberName(), true);
            row(table, t.get("memberCode"), d.memberCode() != null ? d.memberCode() : "—", false);
            row(table, t.get("plan"), d.planName() != null ? d.planName() : "—", false);
            row(table, t.get("period"), DATE.format(d.startDate()) + " " + t.get("to") + " " + DATE.format(d.endDate()), false);
            row(table, t.get("amount"), rupees(d.amount()), true);
            row(table, t.get("mode"), d.mode() != null ? t.get(d.mode().name()) : "—", false);
            document.add(table);

            if (d.cancelled()) {
                Paragraph cancelled = fonts.paragraph(t.get("cancelled"), 10, true, CANCELLED);
                cancelled.setSpacingBefore(10);
                document.add(cancelled);
            }
            Paragraph note = fonts.paragraph(t.get("notInvoice"), 9, false, MUTED);
            note.setSpacingBefore(18);
            document.add(note);
            document.add(fonts.paragraph("SYNO", 8, false, MUTED));
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to build the receipt", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return out.toByteArray();
    }

    private void row(PdfPTable table, String label, String value, boolean bold) {
        PdfPCell left = new PdfPCell(fonts.phrase(label, 9, false, MUTED));
        PdfPCell right = new PdfPCell(fonts.phrase(value, 10, bold, Color.BLACK));
        for (PdfPCell c : List.of(left, right)) {
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(LINE);
            c.setPaddingTop(6);
            c.setPaddingBottom(6);
            table.addCell(c);
        }
    }

    /** Indian grouping (₹1,50,000.00): Java's en-IN number format groups by thousands only. */
    public static String rupees(BigDecimal amount) {
        if (amount == null) return "—";
        String plain = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String whole = plain.substring(0, plain.length() - 3);
        StringBuilder grouped = new StringBuilder();
        int len = whole.length();
        for (int i = 0; i < len; i++) {
            int fromEnd = len - i;
            if (i > 0 && (fromEnd == 3 || (fromEnd > 3 && (fromEnd - 3) % 2 == 0))) grouped.append(',');
            grouped.append(whole.charAt(i));
        }
        return "₹" + grouped + plain.substring(plain.length() - 3);
    }
}
