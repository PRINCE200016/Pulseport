package com.pulseport.report;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Renders a bilingual poster with a Devanagari gym name (master plan D20). The rendered page is
 * written to target/poster-preview/ for a visual check of matras and conjuncts; the assertions
 * cover what can be checked automatically: embedded fonts, page count and a readable QR.
 */
class QrPosterRenderingTest {

    private static final Path PREVIEW_DIR = Path.of("target", "poster-preview");
    private static final String URL = "https://pulseport.example/join/3f9c2a7e";

    private static QrCodeService qrCodeService;

    @BeforeAll
    static void setUp() {
        qrCodeService = new QrCodeService(new PdfFonts());
    }

    @Test
    @DisplayName("Devanagari gym name poster: Noto fonts embedded, one page, QR decodes; PNG saved for review")
    void devanagariPoster() throws Exception {
        byte[] pdf = qrCodeService.poster(new PosterContent(
                "Scan to join", "जुड़ने के लिए स्कैन करें",
                "शक्ति फिटनेस · Main Branch (मुख्य शाखा)", URL,
                List.of("Scan the QR code with your phone camera.",
                        "फ़ॉर्म भरें और सहमति दें।",
                        "Wait for approval from your gym.")));

        Files.createDirectories(PREVIEW_DIR);
        Files.write(PREVIEW_DIR.resolve("shakti-fitness-poster.pdf"), pdf);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);

            List<PDFont> fonts = fonts(document.getPage(0));
            assertThat(fonts).extracting(PDFont::getName)
                    .anySatisfy(name -> assertThat(name).contains("NotoSansDevanagari"))
                    .anySatisfy(name -> assertThat(name).contains("NotoSans-"));
            assertThat(fonts).as("every font is embedded").allMatch(PDFont::isEmbedded);

            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 150);
            Path png = PREVIEW_DIR.resolve("shakti-fitness-poster.png");
            ImageIO.write(page, "PNG", png.toFile());
            assertThat(png).exists();

            String decoded = new MultiFormatReader().decode(
                    new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(page)))).getText();
            assertThat(decoded).isEqualTo(URL);
        }
    }

    @Test
    @DisplayName("platform registration poster (long lines that wrap) embeds only Noto fonts; PNG saved for review")
    void platformPoster() throws Exception {
        byte[] pdf = qrCodeService.poster(new PosterContent(
                "Scan to register your gym", "अपना जिम रजिस्टर करने के लिए स्कैन करें",
                "Run your members, branches and renewals on PulsePort", URL,
                List.of("Scan the QR code with your phone camera.",
                        "Fill in your gym, first branch and owner details.",
                        "Wait for approval. You will receive an email when your gym is active.")));
        Files.createDirectories(PREVIEW_DIR);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            ImageIO.write(new PDFRenderer(document).renderImageWithDPI(0, 150), "PNG",
                    PREVIEW_DIR.resolve("platform-registration-poster.png").toFile());
            assertThat(fonts(document.getPage(0))).extracting(PDFont::getName)
                    .allSatisfy(name -> assertThat(name).contains("NotoSans"));
            assertThat(fonts(document.getPage(0))).allMatch(PDFont::isEmbedded);
        }
    }

    @Test
    @DisplayName("English-only poster uses only the Latin font")
    void latinOnlyPoster() throws Exception {
        byte[] pdf = qrCodeService.poster(new PosterContent("Scan to join", null, "Iron Temple", URL, List.of("Scan.")));
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(fonts(document.getPage(0))).extracting(PDFont::getName)
                    .allSatisfy(name -> assertThat(name).contains("NotoSans").doesNotContain("Devanagari"));
        }
    }

    private static List<PDFont> fonts(PDPage page) throws IOException {
        PDResources resources = page.getResources();
        List<PDFont> fonts = new ArrayList<>();
        for (COSName name : resources.getFontNames()) {
            fonts.add(resources.getFont(name));
        }
        return fonts;
    }
}
