package com.pulseport.report;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * D20: centred poster lines are centred by their printed (shaped) width. Each line is drawn alone
 * on an A4 page with equal left and right margins, rendered with PDFBox, and the horizontal centre
 * of the ink is compared with the centre of the page.
 */
class CenteredTextTest {

    private static final float MARGIN = 56;
    private static final int DPI = 150;
    private static PdfFonts fonts;

    @BeforeAll
    static void setUp() {
        fonts = new PdfFonts();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "अपना जिम रजिस्टर करने के लिए स्कैन करें",
            "जुड़ने के लिए स्कैन करें",
            "Iron Temple – कोथरूड शाखा",
            "Scan to join"})
    void sharedHelperCentresShapedText(String text) throws Exception {
        float width = PageSize.A4.getWidth() - 2 * MARGIN;
        float helperOffset = inkOffset(size -> fonts.centered(text, size, true, Color.BLACK, width));
        float nativeOffset = inkOffset(size -> {
            Paragraph p = fonts.paragraph(text, size, true, Color.BLACK);
            p.setAlignment(Element.ALIGN_CENTER);
            return p;
        });
        System.out.printf("centring offset for \"%s\": helper %.2f pt, OpenPDF %.2f pt%n", text, helperOffset, nativeOffset);

        assertThat(Math.abs(helperOffset)).as("helper offset in points").isLessThan(1.5f);
    }

    /** Distance in points from the page centre to the centre of the ink of a 26pt line. */
    private static float inkOffset(Function<Float, Paragraph> line) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, MARGIN, MARGIN, MARGIN, MARGIN);
        PdfWriter.getInstance(document, out);
        document.open();
        document.add(line.apply(26f));
        document.close();

        try (PDDocument pdf = Loader.loadPDF(out.toByteArray())) {
            BufferedImage page = new PDFRenderer(pdf).renderImageWithDPI(0, DPI);
            int left = Integer.MAX_VALUE;
            int right = -1;
            for (int y = 0; y < page.getHeight() / 4; y++) {
                for (int x = 0; x < page.getWidth(); x++) {
                    int rgb = page.getRGB(x, y);
                    int luminance = ((rgb >> 16 & 0xFF) + (rgb >> 8 & 0xFF) + (rgb & 0xFF)) / 3;
                    if (luminance < 160) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                    }
                }
            }
            assertThat(right).as("ink found").isGreaterThan(left);
            float inkCentre = (left + right) / 2f;
            float pageCentre = page.getWidth() / 2f;
            return (inkCentre - pageCentre) * 72f / DPI;
        }
    }
}
