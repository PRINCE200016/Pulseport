package com.pulseport.welcome;

import com.pulseport.branding.OpeningDay;
import com.pulseport.notification.EmailMessage;
import com.pulseport.notification.EmailSender;
import com.pulseport.notification.EmailService;
import com.pulseport.report.PdfFonts;
import com.pulseport.report.QrCodeService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * W3: the PDF welcome kits and the branded emails, built for real (no Spring). Each kit is also
 * rendered to target/welcome-preview/ for a visual check.
 */
class WelcomeKitTest {

    private static final Path PREVIEW = Path.of("target", "welcome-preview");
    private static final MarketingProperties MARKETING = new MarketingProperties("https://pulseport.app/", "hello@pulseport.app", "+91 98765 00000");
    private static PdfFonts fonts;
    private static QrCodeService qr;

    private final RemoteImages images = mock(RemoteImages.class);
    private final WelcomePdf pdf = new WelcomePdf(fonts, qr, images, MARKETING);

    @BeforeAll
    static void loadFonts() throws Exception {
        fonts = new PdfFonts();
        qr = new QrCodeService(fonts);
        Files.createDirectories(PREVIEW);
    }

    static MemberWelcome member() {
        List<OpeningDay> week = new ArrayList<>();
        for (String day : List.of("MON", "TUE", "WED", "THU", "FRI", "SAT")) week.add(new OpeningDay(day, false, "06:00", "22:00"));
        week.add(new OpeningDay("SUN", true, null, null));
        return new MemberWelcome("priya@example.com", "प्रिया क्षत्रिय", "GYM0007-M0042", "शक्ति फ़िटनेस", "GYM0007",
                "https://res.cloudinary.com/demo/image/upload/v1/pulseport/gyms/7/logo.png", "Kothrud", "12 MG Road, Pune",
                "9876500001", "9876543210", "Welcome to the family! Ask any trainer for a free first session.",
                List.of("CARDIO", "STEAM_SAUNA", "PARKING"), week, "Monthly", LocalDate.of(2026, 10, 14), LocalDate.of(2026, 11, 12),
                "https://pulseport.app/login");
    }

    static GymWelcome gym() {
        return new GymWelcome("owner@irontemple.in", "Asha Kulkarni", "Iron Temple", "GYM0007", "Pro Monthly",
                LocalDate.of(2026, 10, 14), LocalDate.of(2026, 11, 13), 3, null, true, "Kothrud",
                "https://pulseport.app/join/abc123", "https://pulseport.app/login");
    }

    private static String text(byte[] bytes, String preview) throws Exception {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            for (int i = 0; i < document.getNumberOfPages(); i++) {
                ImageIO.write(new PDFRenderer(document).renderImageWithDPI(i, 110), "PNG", PREVIEW.resolve(preview + "-" + (i + 1) + ".png").toFile());
            }
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void memberKitHasTheCardTheGymAndTheReferralFooter() throws Exception {
        when(images.logo(anyString())).thenReturn(Optional.of(qr.png("logo", 64)));
        byte[] bytes = pdf.member(member());

        String text = text(bytes, "member-kit");
        assertThat(text).contains("GYM0007-M0042", "Monthly", "14 October 2026", "12 November 2026", "Kothrud", "12 MG Road",
                "Steam & sauna", "Monday – Saturday", "Sunday", "Closed", "Ask any trainer",
                "https://pulseport.app/?ref=GYM0007", "Get started in three steps");
        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    void ownerKitHasFactsChecklistReferralAndTheJoinQrPage() throws Exception {
        when(images.logo(anyString())).thenReturn(Optional.empty());
        byte[] bytes = pdf.owner(gym());

        String text = text(bytes, "owner-kit");
        assertThat(text).contains("GYM0007", "Pro Monthly", "Unlimited", "Included", "Your first week", "hello@pulseport.app",
                "+91 98765 00000", "Grow with PulsePort", "Scan to join Iron Temple", "https://pulseport.app/join/abc123");
        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertThat(document.getNumberOfPages()).isEqualTo(2);
        }
    }

    @Test
    void branchAdminQuickStartNeverHoldsAPassword() throws Exception {
        byte[] bytes = pdf.branchAdmin("Neha Joshi", "Iron Temple", "Kothrud", "https://pulseport.app/login", "neha@example.com");

        String text = text(bytes, "branch-admin-kit");
        assertThat(text).contains("Branch admin quick start", "Kothrud", "neha@example.com", "Approvals", "temporary password from your email");
        assertThat(text.toLowerCase()).doesNotContain("temporary password:");
    }

    @Test
    void hoursAreGroupedAndNamesShortened() {
        assertThat(WelcomePdf.hours(member().openingHours())).isEqualTo("Monday – Saturday  06:00 – 22:00\nSunday  Closed");
        assertThat(WelcomePdf.hours(List.of())).isNull();
        assertThat(WelcomePdf.firstName("  Asha  Kulkarni ")).isEqualTo("Asha");
        assertThat(WelcomePdf.firstName(null)).isEqualTo("there");
    }

    @Test
    void htmlEscapesGymTextAndLinksOnlyWebUrls() {
        String html = EmailHtml.start("pre", "Gym <b>One</b>", "javascript:alert(1)")
                .heading("Hi <script>alert(1)</script>")
                .quote("Line 1\n<img src=x onerror=alert(1)>")
                .facts(List.<String[]>of(new String[] {"Code", "A&B"}))
                .button("Open", "javascript:alert(2)")
                .button("Sign in", "https://pulseport.app/login")
                .finish("Footer", "Visit", "https://pulseport.app/?ref=GYM0007");
        assertThat(html).doesNotContain("<script>", "<img src=x", "javascript:", "<b>One</b>")
                .contains("&lt;script&gt;", "Line 1<br>", "A&amp;B", "href=\"https://pulseport.app/login\"",
                        "href=\"https://pulseport.app/?ref=GYM0007\"");
    }

    @Test
    void remoteImagesOnlyFetchCloudinaryHttpsAsPng() {
        assertThat(RemoteImages.pngUrl("https://res.cloudinary.com/demo/image/upload/v1/pulseport/gyms/7/logo.webp"))
                .hasValueSatisfying(u -> assertThat(u.toString()).contains("/image/upload/f_png,c_limit,w_256,h_256/v1/"));
        assertThat(RemoteImages.pngUrl("http://res.cloudinary.com/demo/image/upload/v1/x.png")).isEmpty();
        assertThat(RemoteImages.pngUrl("https://169.254.169.254/latest/meta-data")).isEmpty();
        assertThat(RemoteImages.pngUrl("https://res.cloudinary.com.evil.example/image/upload/x.png")).isEmpty();
        assertThat(RemoteImages.pngUrl(null)).isEmpty();
    }

    @Test
    void emailServiceAttachesTheKitsAndStillSendsWhenAKitFails() {
        List<EmailMessage> sent = new ArrayList<>();
        EmailSender sender = sent::add;
        when(images.logo(anyString())).thenReturn(Optional.empty());
        EmailService service = new EmailService(sender, pdf, MARKETING);

        service.sendMemberApproved(member());
        EmailMessage welcome = sent.get(0);
        assertThat(welcome.subject()).contains("शक्ति फ़िटनेस");
        assertThat(welcome.htmlBody()).contains("GYM0007-M0042", "Ask any trainer", "https://pulseport.app/?ref=GYM0007");
        assertThat(welcome.textBody()).contains("GYM0007-M0042");
        assertThat(welcome.attachments()).singleElement().satisfies(a -> {
            assertThat(a.fileName()).isEqualTo("welcome-kit-gym0007-m0042.pdf");
            assertThat(a.contentType()).isEqualTo("application/pdf");
            assertThat(new String(a.content(), 0, 5)).isEqualTo("%PDF-");
        });

        service.sendGymApproved(gym());
        assertThat(sent.get(1).attachments()).singleElement().satisfies(a -> assertThat(a.fileName()).isEqualTo("pulseport-onboarding-kit-gym0007.pdf"));

        service.sendBranchAdminCredentials("neha@example.com", "Neha", "Iron Temple", "Kothrud", "https://pulseport.app/login", "Tmp-Pass-123", false);
        service.sendBranchAdminCredentials("neha@example.com", "Neha", "Iron Temple", "Kothrud", "https://pulseport.app/login", "Tmp-Pass-456", true);
        assertThat(sent.get(2).sensitive()).isTrue();
        assertThat(sent.get(2).attachments()).hasSize(1);
        assertThat(sent.get(3).attachments()).isEmpty();
        assertThat(sent.get(2).toString()).doesNotContain("Tmp-Pass-123");

        WelcomePdf broken = mock(WelcomePdf.class);
        when(broken.member(org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException("font missing"));
        new EmailService(sender, broken, MARKETING).sendMemberApproved(member());
        assertThat(sent.get(4).attachments()).isEmpty();
        assertThat(sent.get(4).htmlBody()).isNotNull();

        service.sendMemberRequestReceived("a@example.com", "Asha", "Iron Temple", "Kothrud", null, "GYM0007");
        service.sendGymRegistrationReceived("o@example.com", "Asha", "Iron Temple");
        assertThat(sent.get(5).subject()).isEqualTo("Iron Temple - registration received");
        assertThat(sent.get(6).htmlBody()).contains("We review your registration");
    }
}
