package com.pulseport.welcome;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.pulseport.branding.OpeningDay;
import com.pulseport.report.PdfFonts;
import com.pulseport.report.QrCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The PDF welcome kits (W3, D44), in English with Devanagari names rendered through {@link PdfFonts}
 * (D20): the member's (member card with a QR of the member code, plan, the gym's details and how to
 * start), the owner's (gym facts, a first-week checklist, support, the referral invitation and the
 * first branch's join QR) and the Branch Admin's quick start (never the password). Every page ends
 * with the PulsePort line and the site link carrying the gym's referral code.
 */
@Component
@RequiredArgsConstructor
public class WelcomePdf {

    static final Color HARBOUR = new Color(0x0D, 0x4A, 0x5E);
    static final Color PULSE = new Color(0xC7, 0x25, 0x3E);
    static final Color MUTED = new Color(0x5B, 0x6B, 0x72);
    static final Color LINE = new Color(0xDC, 0xE3, 0xE6);
    static final Color SOFT = new Color(0xF5, 0xF7, 0xF8);
    private static final float MARGIN = 40;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
    private static final Map<String, String> DAYS = Map.of("MON", "Monday", "TUE", "Tuesday", "WED", "Wednesday",
            "THU", "Thursday", "FRI", "Friday", "SAT", "Saturday", "SUN", "Sunday");
    static final Map<String, String> FACILITIES = Map.ofEntries(Map.entry("CARDIO", "Cardio"),
            Map.entry("STRENGTH", "Strength training"), Map.entry("FUNCTIONAL", "Functional training"),
            Map.entry("PERSONAL_TRAINING", "Personal training"), Map.entry("GROUP_CLASSES", "Group classes"),
            Map.entry("YOGA", "Yoga"), Map.entry("ZUMBA", "Zumba & dance"), Map.entry("NUTRITION", "Diet guidance"),
            Map.entry("STEAM_SAUNA", "Steam & sauna"), Map.entry("AIR_CONDITIONED", "Air-conditioned"),
            Map.entry("LOCKERS", "Lockers"), Map.entry("SHOWERS", "Showers"), Map.entry("PARKING", "Parking"),
            Map.entry("WOMEN_FRIENDLY", "Women-friendly"));

    private final PdfFonts fonts;
    private final QrCodeService qr;
    private final RemoteImages images;
    private final MarketingProperties marketing;

    // ---- Member ----------------------------------------------------------------------------

    public byte[] member(MemberWelcome w) {
        return render("Welcome to " + w.gymName(), w.gymCode(), (doc, writer) -> {
            doc.add(header(w.gymName(), "Member welcome kit", w.logoUrl()));
            doc.add(spaced(fonts.paragraph("Welcome to the family, " + firstName(w.fullName()) + "!", 20, true, Color.BLACK), 14, 4));
            doc.add(spaced(fonts.paragraph(w.welcomeMessage() != null ? w.welcomeMessage()
                    : "We're glad you're here. Here is everything you need for a great start.", 11, false, MUTED), 0, 12));
            doc.add(memberCard(w));

            doc.add(sectionTitle("Your gym"));
            List<String[]> rows = new ArrayList<>();
            rows.add(new String[] {"Branch", w.branchName()});
            if (w.branchAddress() != null) rows.add(new String[] {"Address", w.branchAddress()});
            if (w.branchPhone() != null) rows.add(new String[] {"Phone", "+91 " + w.branchPhone()});
            if (w.whatsapp() != null) rows.add(new String[] {"WhatsApp", "+91 " + w.whatsapp()});
            String hours = hours(w.openingHours());
            if (hours != null) rows.add(new String[] {"Opening hours", hours});
            if (w.facilities() != null && !w.facilities().isEmpty()) {
                rows.add(new String[] {"Facilities", w.facilities().stream().map(f -> FACILITIES.getOrDefault(f, f)).collect(Collectors.joining(", "))});
            }
            doc.add(facts(rows));

            doc.add(sectionTitle("Get started in three steps"));
            doc.add(stepsWithQr(List.of(
                    "Sign in at " + w.loginUrl() + " with this email address and the password you chose.",
                    "Allow health tracking in the app and set your goals for steps, sleep and water.",
                    "Log your day in under a minute, or tell Pulsy, your AI workout buddy, what you did."),
                    w.loginUrl(), "Open the app"));
        });
    }

    private PdfPTable memberCard(MemberWelcome w) throws IOException, DocumentException {
        PdfPTable card = new PdfPTable(new float[] {2.2f, 1f});
        card.setWidthPercentage(100);
        card.setSpacingAfter(16);
        PdfPCell left = new PdfPCell();
        left.setBorder(Rectangle.NO_BORDER);
        left.setPadding(14);
        left.addElement(fonts.paragraph("MEMBER CARD", 9, true, PULSE));
        left.addElement(fonts.paragraph(w.fullName(), 16, true, Color.BLACK));
        left.addElement(fonts.paragraph(w.memberCode(), 18, true, HARBOUR));
        left.addElement(fonts.paragraph(w.planName() + " · " + w.branchName(), 10, false, MUTED));
        left.addElement(fonts.paragraph("Valid " + DATE.format(w.startDate()) + " to " + DATE.format(w.endDate()), 10, true, Color.BLACK));
        PdfPCell right = new PdfPCell();
        right.setBorder(Rectangle.NO_BORDER);
        right.setPadding(10);
        Image code = Image.getInstance(qr.png(w.memberCode(), 256));
        code.scaleToFit(104, 104);
        code.setAlignment(Element.ALIGN_CENTER);
        right.addElement(code);
        right.addElement(centeredSmall("Show at the desk"));
        for (PdfPCell c : List.of(left, right)) {
            c.setBackgroundColor(SOFT);
            card.addCell(c);
        }
        PdfPTable frame = new PdfPTable(1);
        frame.setWidthPercentage(100);
        frame.setSpacingAfter(16);
        PdfPCell holder = new PdfPCell(card);
        holder.setBorderColor(PULSE);
        holder.setBorderWidth(1.5f);
        holder.setPadding(0);
        frame.addCell(holder);
        return frame;
    }

    // ---- Owner -----------------------------------------------------------------------------

    public byte[] owner(GymWelcome w) {
        return render("Welcome to PulsePort", w.gymCode(), (doc, writer) -> {
            doc.add(header("PulsePort", "Onboarding kit for " + w.gymName(), null));
            doc.add(spaced(fonts.paragraph("Welcome aboard, " + firstName(w.ownerName()) + "!", 20, true, Color.BLACK), 14, 4));
            doc.add(spaced(fonts.paragraph(w.gymName() + " is live on PulsePort. Here is your account at a glance and a plan for "
                    + "your first week.", 11, false, MUTED), 0, 12));
            doc.add(facts(List.of(
                    new String[] {"Gym code", w.gymCode()},
                    new String[] {"Plan", w.planName()},
                    new String[] {"Subscription", DATE.format(w.startDate()) + " to " + DATE.format(w.endDate())},
                    new String[] {"Branches allowed", w.maxBranches() == null ? "Unlimited" : String.valueOf(w.maxBranches())},
                    new String[] {"Members allowed", w.maxMembers() == null ? "Unlimited" : String.valueOf(w.maxMembers())},
                    new String[] {"Pulsy AI buddy", w.aiBuddy() ? "Included" : "Not in this plan"})));

            doc.add(sectionTitle("Your first week"));
            doc.add(stepsWithQr(List.of(
                    "Sign in at " + w.loginUrl() + " with your email and password.",
                    "Upload your logo and fill in your gym page: photos, facilities, hours and an offer.",
                    "Create your membership plans with prices.",
                    "Add your other branches and their branch admins.",
                    "Print the QR poster on the next page and put it at the front desk.",
                    "Approve members as they join; they get their own welcome kit.",
                    "Check renewals due each week and try the reports."),
                    w.loginUrl(), "Sign in"));

            doc.add(sectionTitle("Help when you need it"));
            List<String[]> support = new ArrayList<>();
            if (marketing.supportEmail() != null) support.add(new String[] {"Email", marketing.supportEmail()});
            if (marketing.supportPhone() != null) support.add(new String[] {"Phone / WhatsApp", marketing.supportPhone()});
            support.add(new String[] {"Website", marketing.website()});
            doc.add(facts(support));

            doc.add(highlight("Grow with PulsePort",
                    "Know another gym owner? Share your gym code " + w.gymCode() + " or this link: "
                            + marketing.referralUrl(w.gymCode()) + ". When they register with it, we'll know you sent them."));

            if (w.branchJoinUrl() != null) {
                doc.newPage();
                doc.add(header(w.gymName(), "Branch join QR · " + w.branchName(), null));
                doc.add(spaced(fonts.centered("Scan to join " + w.gymName(), 24, true, Color.BLACK, pageWidth()), 30, 16));
                Image join = Image.getInstance(qr.png(w.branchJoinUrl(), 512));
                join.scaleToFit(300, 300);
                join.setAlignment(Element.ALIGN_CENTER);
                doc.add(join);
                doc.add(spaced(fonts.centered(w.branchJoinUrl(), 8, false, MUTED, pageWidth()), 6, 18));
                doc.add(fonts.paragraph("1.  Open your phone camera.", 12, false, Color.BLACK));
                doc.add(fonts.paragraph("2.  Scan the QR code.", 12, false, Color.BLACK));
                doc.add(fonts.paragraph("3.  See our gym page, then fill the form and wait for approval.", 12, false, Color.BLACK));
            }
        });
    }

    // ---- Branch Admin ----------------------------------------------------------------------

    /** The quick start for a new Branch Admin; the temporary password stays in the email only. */
    public byte[] branchAdmin(String fullName, String gymName, String branchName, String loginUrl, String email) {
        return render("Branch admin quick start", null, (doc, writer) -> {
            doc.add(header(gymName, "Branch admin quick start · " + branchName, null));
            doc.add(spaced(fonts.paragraph("Welcome to the team, " + firstName(fullName) + "!", 20, true, Color.BLACK), 14, 4));
            doc.add(spaced(fonts.paragraph("You run " + branchName + " on PulsePort. This page shows where everything is.",
                    11, false, MUTED), 0, 12));
            doc.add(facts(List.of(new String[] {"Sign in at", loginUrl}, new String[] {"Your email", email},
                    new String[] {"First sign-in", "Use the temporary password from your email; you will choose your own."})));
            doc.add(sectionTitle("Your daily routine"));
            doc.add(stepsWithQr(List.of(
                    "Approvals: approve new members from your branch QR with a plan and start date.",
                    "Renewals: renew memberships that end this week.",
                    "Attendance: check members in by member code, if your branch records visits.",
                    "Announcements: tell your branch about holidays, classes and offers.",
                    "QR poster: download and print your branch's join poster.",
                    "Pulsy: ask for your daily brief and draft messages."),
                    loginUrl, "Sign in"));
        });
    }

    // ---- Building blocks -------------------------------------------------------------------

    @FunctionalInterface
    interface Body {
        void write(Document document, PdfWriter writer) throws DocumentException, IOException;
    }

    private byte[] render(String title, String gymCode, Body body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, MARGIN, MARGIN, MARGIN, 64);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            String footer = "Powered by PulsePort · gym software with Pulsy, an AI workout buddy · " + marketing.referralUrl(gymCode);
            writer.setPageEvent(new PdfPageEventHelper() {
                @Override
                public void onEndPage(PdfWriter w, Document d) {
                    ColumnText.showTextAligned(w.getDirectContent(), Element.ALIGN_LEFT, fonts.phrase(footer, 7.5f, false, MUTED),
                            d.left(), d.bottom() - 28, 0);
                    ColumnText.showTextAligned(w.getDirectContent(), Element.ALIGN_RIGHT,
                            fonts.phrase(String.valueOf(w.getPageNumber()), 8, false, MUTED), d.right(), d.bottom() - 28, 0);
                }
            });
            document.addTitle(title);
            document.addCreator("PulsePort");
            document.open();
            body.write(document, writer);
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Failed to build welcome kit", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return out.toByteArray();
    }

    /** A Harbour band with the logo (if any) and two lines of white text. */
    private PdfPTable header(String title, String subtitle, String logoUrl) throws DocumentException {
        Optional<byte[]> logo = images.logo(logoUrl);
        PdfPTable band = logo.isPresent() ? new PdfPTable(new float[] {0.9f, 5f}) : new PdfPTable(1);
        band.setWidthPercentage(100);
        if (logo.isPresent()) {
            try {
                Image image = Image.getInstance(logo.get());
                image.scaleToFit(52, 52);
                PdfPCell cell = new PdfPCell(image, false);
                styleBand(cell);
                cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                band.addCell(cell);
            } catch (IOException | RuntimeException e) {
                band = new PdfPTable(1);
                band.setWidthPercentage(100);
            }
        }
        PdfPCell text = new PdfPCell();
        styleBand(text);
        text.addElement(fonts.paragraph(title, 20, true, Color.WHITE));
        text.addElement(fonts.paragraph(subtitle, 10, false, Color.WHITE));
        band.addCell(text);
        return band;
    }

    private static void styleBand(PdfPCell cell) {
        cell.setBackgroundColor(HARBOUR);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(14);
    }

    private Paragraph sectionTitle(String text) {
        return spaced(fonts.paragraph(text, 13, true, HARBOUR), 10, 6);
    }

    private PdfPTable facts(List<String[]> rows) {
        PdfPTable table = new PdfPTable(new float[] {1.3f, 3f});
        table.setWidthPercentage(100);
        table.setSpacingAfter(10);
        for (String[] row : rows) {
            table.addCell(cell(fonts.phrase(row[0], 9.5f, false, MUTED)));
            table.addCell(cell(fonts.phrase(row[1] == null ? "-" : row[1], 10.5f, true, Color.BLACK)));
        }
        return table;
    }

    private PdfPCell cell(com.lowagie.text.Phrase phrase) {
        PdfPCell cell = new PdfPCell(phrase);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(LINE);
        cell.setPaddingTop(5);
        cell.setPaddingBottom(7);
        cell.setLeading(0, 1.35f);
        return cell;
    }

    /** Numbered steps on the left, a QR code to {@code url} on the right. */
    private PdfPTable stepsWithQr(List<String> steps, String url, String caption) throws IOException, DocumentException {
        PdfPTable table = new PdfPTable(new float[] {3.4f, 1f});
        table.setWidthPercentage(100);
        table.setSpacingAfter(10);
        PdfPCell left = new PdfPCell();
        left.setBorder(Rectangle.NO_BORDER);
        for (int i = 0; i < steps.size(); i++) {
            Paragraph step = fonts.paragraph((i + 1) + ".  " + steps.get(i), 10.5f, false, Color.BLACK);
            step.setSpacingAfter(4);
            left.addElement(step);
        }
        PdfPCell right = new PdfPCell();
        right.setBorder(Rectangle.NO_BORDER);
        Image code = Image.getInstance(qr.png(url, 256));
        code.scaleToFit(84, 84);
        code.setAlignment(Element.ALIGN_CENTER);
        right.addElement(code);
        right.addElement(centeredSmall(caption));
        table.addCell(left);
        table.addCell(right);
        return table;
    }

    private PdfPTable highlight(String title, String body) {
        PdfPTable box = new PdfPTable(1);
        box.setWidthPercentage(100);
        box.setSpacingBefore(8);
        PdfPCell cell = new PdfPCell();
        cell.setBorderColor(PULSE);
        cell.setBorderWidth(1.2f);
        cell.setBackgroundColor(new Color(0xFD, 0xEE, 0xF0));
        cell.setPadding(12);
        cell.addElement(fonts.paragraph(title, 12, true, PULSE));
        cell.addElement(fonts.paragraph(body, 10.5f, false, Color.BLACK));
        box.addCell(cell);
        return box;
    }

    private Paragraph centeredSmall(String text) {
        Paragraph p = fonts.paragraph(text, 8, false, MUTED);
        p.setAlignment(Element.ALIGN_CENTER);
        return p;
    }

    private static Paragraph spaced(Paragraph p, float before, float after) {
        p.setSpacingBefore(before);
        p.setSpacingAfter(after);
        return p;
    }

    private static float pageWidth() {
        return PageSize.A4.getWidth() - 2 * MARGIN;
    }

    /** "Monday – Saturday 06:00 – 22:00" style lines: consecutive days with the same hours grouped. */
    static String hours(List<OpeningDay> days) {
        if (days == null || days.size() != 7) {
            return null;
        }
        List<String> lines = new ArrayList<>();
        int i = 0;
        while (i < days.size()) {
            OpeningDay first = days.get(i);
            int j = i;
            while (j + 1 < days.size() && same(days.get(j + 1), first)) {
                j++;
            }
            String range = i == j ? DAYS.get(first.day()) : DAYS.get(first.day()) + " – " + DAYS.get(days.get(j).day());
            lines.add(range + "  " + (first.closed() ? "Closed" : first.opens() + " – " + first.closes()));
            i = j + 1;
        }
        return String.join("\n", lines);
    }

    private static boolean same(OpeningDay a, OpeningDay b) {
        return a.closed() == b.closed() && (a.closed() || (a.opens().equals(b.opens()) && a.closes().equals(b.closes())));
    }

    static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "there";
        }
        return fullName.trim().split("\\s+")[0];
    }

    /** "Monthly plan · until 12 November 2026"-style date for email text. */
    static String date(LocalDate date) {
        return date == null ? "-" : DATE.format(date);
    }
}
