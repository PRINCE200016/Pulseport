package com.pulseport.memberreport;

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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A member report (D97) on one A4 page in English or Hindi, in the embedded fonts of {@link PdfFonts}
 * (D20) with OpenPDF like the owner's monthly report (D84): the period's numbers, then Pulsy's text.
 */
@Component
@RequiredArgsConstructor
public class MemberReportPdf {

    private static final Color HARBOUR = new Color(0x0D, 0x4A, 0x5E);
    private static final Color MUTED = new Color(0x5B, 0x6B, 0x72);
    private static final Color LINE = new Color(0xDC, 0xE3, 0xE6);

    private static final Map<String, String> EN = Map.ofEntries(
            Map.entry("WEEK", "Your weekly report"), Map.entry("MONTH", "Your monthly report"), Map.entry("from", "Pulsy at"),
            Map.entry("numbers", "Your numbers"), Map.entry("visits", "Gym visits"), Map.entry("before", "before"),
            Map.entry("streak", "Longest streak (days)"), Map.entry("rest", "Rest days"), Map.entry("workouts", "Workouts"),
            Map.entry("minutes", "min"), Map.entry("effort", "Average effort (1-5)"), Map.entry("trained", "Body parts trained"),
            Map.entry("missed", "Not trained"), Map.entry("steps", "Average steps (goal)"), Map.entry("sleep", "Average sleep (goal)"),
            Map.entry("hours", "h"), Map.entry("water", "Average water (goal)"), Map.entry("weight", "Weight change"),
            Map.entry("mood", "Average mood (1-5)"), Map.entry("xp", "XP earned"), Map.entry("level", "Level"),
            Map.entry("wentWell", "What went well"), Map.entry("mistakes", "Mistakes"), Map.entry("fixNext", "What to fix next"),
            Map.entry("actions", "Three actions"), Map.entry("none", "—"),
            Map.entry("note", "Made from your visits and logs. Turn these emails off in the app: Me › Reports."));
    private static final Map<String, String> HI = Map.ofEntries(
            Map.entry("WEEK", "आपकी साप्ताहिक रिपोर्ट"), Map.entry("MONTH", "आपकी मासिक रिपोर्ट"), Map.entry("from", "Pulsy,"),
            Map.entry("numbers", "आपके आँकड़े"), Map.entry("visits", "जिम आए (दिन)"), Map.entry("before", "पिछली बार"),
            Map.entry("streak", "सबसे लंबा सिलसिला (दिन)"), Map.entry("rest", "आराम के दिन"), Map.entry("workouts", "वर्कआउट"),
            Map.entry("minutes", "मिनट"), Map.entry("effort", "औसत मेहनत (1-5)"), Map.entry("trained", "ट्रेन किए अंग"),
            Map.entry("missed", "छूटे अंग"), Map.entry("steps", "औसत स्टेप्स (लक्ष्य)"), Map.entry("sleep", "औसत नींद (लक्ष्य)"),
            Map.entry("hours", "घंटे"), Map.entry("water", "औसत पानी (लक्ष्य)"), Map.entry("weight", "वज़न में बदलाव"),
            Map.entry("mood", "औसत मूड (1-5)"), Map.entry("xp", "कमाए XP"), Map.entry("level", "लेवल"),
            Map.entry("wentWell", "क्या अच्छा रहा"), Map.entry("mistakes", "गलतियाँ"), Map.entry("fixNext", "आगे क्या सुधारें"),
            Map.entry("actions", "तीन काम"), Map.entry("none", "—"),
            Map.entry("note", "आपकी हाज़िरी और लॉग से बनी। ये ईमेल ऐप में बंद करें: Me › Reports।"));

    private final PdfFonts fonts;

    public byte[] render(String gymName, ReportPeriod period, LocalDate start, LocalDate end, ReportStats s, ReportContent c, String lang) {
        Map<String, String> t = "hi".equals(lang) ? HI : EN;
        DateTimeFormatter date = DateTimeFormatter.ofPattern("d MMM yyyy", "hi".equals(lang) ? Locale.forLanguageTag("hi-IN") : Locale.ENGLISH);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle(t.get(period.name()) + " " + start);
            document.addCreator("SYNO");
            document.open();
            document.add(fonts.paragraph(t.get("from") + " " + gymName, 10, false, MUTED));
            document.add(fonts.paragraph(t.get(period.name()), 18, true, HARBOUR));
            document.add(fonts.paragraph(date.format(start) + " – " + date.format(end), 11, false, MUTED));

            section(document, t.get("numbers"));
            PdfPTable table = new PdfPTable(new float[] {2f, 1.6f});
            table.setWidthPercentage(100);
            row(table, t.get("visits"), s.visitDays() + "  (" + t.get("before") + " " + s.previousVisitDays() + ")");
            row(table, t.get("streak"), String.valueOf(s.longestVisitStreak()));
            row(table, t.get("rest"), String.valueOf(s.restDays()));
            row(table, t.get("workouts"), s.workouts().sessions() + "  (" + s.workouts().minutes() + " " + t.get("minutes") + ")");
            row(table, t.get("effort"), s.workouts().avgEffort() == null ? t.get("none") : plain(s.workouts().avgEffort()));
            row(table, t.get("trained"), s.workouts().parts().isEmpty() ? t.get("none")
                    : s.workouts().parts().stream().map(p -> p.bodyPart().name().toLowerCase(Locale.ROOT) + " " + p.sessions())
                    .collect(Collectors.joining(", ")));
            row(table, t.get("missed"), s.workouts().missed().isEmpty() ? t.get("none")
                    : s.workouts().missed().stream().map(p -> p.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
            row(table, t.get("steps"), (s.steps().avg() == null ? t.get("none") : String.valueOf(s.steps().avg())) + "  (" + s.steps().goal() + ")");
            row(table, t.get("sleep"), (s.sleep().avgMinutes() == null ? t.get("none") : hours(s.sleep().avgMinutes()) + " " + t.get("hours"))
                    + "  (" + hours(s.sleep().goalMinutes()) + " " + t.get("hours") + ")");
            row(table, t.get("water"), (s.water().avgGlasses() == null ? t.get("none") : plain(s.water().avgGlasses())) + "  ("
                    + s.water().goal() + ")");
            row(table, t.get("weight"), s.weight().change() == null ? t.get("none")
                    : (s.weight().change().signum() > 0 ? "+" : "") + plain(s.weight().change()) + " kg");
            row(table, t.get("mood"), s.mood().avg() == null ? t.get("none") : plain(s.mood().avg()));
            row(table, t.get("xp"), String.valueOf(s.xp().earned()));
            row(table, t.get("level"), s.xp().levelStart() == s.xp().levelEnd() ? String.valueOf(s.xp().levelEnd())
                    : s.xp().levelStart() + " → " + s.xp().levelEnd());
            document.add(table);

            text(document, t.get("wentWell"), c.wentWell());
            text(document, t.get("mistakes"), c.mistakes());
            text(document, t.get("fixNext"), c.fixNext());
            section(document, t.get("actions"));
            List<String> actions = c.actions();
            for (int i = 0; i < actions.size(); i++) {
                document.add(fonts.paragraph((i + 1) + ". " + actions.get(i), 11, false, Color.BLACK));
            }

            Paragraph note = fonts.paragraph(t.get("note"), 8, false, MUTED);
            note.setSpacingBefore(18);
            document.add(note);
            document.add(fonts.paragraph("SYNO", 8, false, MUTED));
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to build the member report", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return out.toByteArray();
    }

    private void section(Document document, String title) throws DocumentException {
        Paragraph p = fonts.paragraph(title, 12, true, HARBOUR);
        p.setSpacingBefore(14);
        p.setSpacingAfter(4);
        document.add(p);
    }

    private void text(Document document, String title, String body) throws DocumentException {
        section(document, title);
        document.add(fonts.paragraph(body, 11, false, Color.BLACK));
    }

    private void row(PdfPTable table, String label, String value) {
        for (PdfPCell c : List.of(new PdfPCell(fonts.phrase(label, 9, false, MUTED)), new PdfPCell(fonts.phrase(value, 10, true, Color.BLACK)))) {
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(LINE);
            c.setPaddingTop(4);
            c.setPaddingBottom(4);
            table.addCell(c);
        }
    }

    private static String hours(int minutes) {
        return plain(BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP));
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
