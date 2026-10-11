package com.pulseport.report;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * QR images (ZXing) and printable A4 QR posters (OpenPDF). Nothing is stored: files are generated
 * on request (D19). Poster text uses the embedded Noto fonts with Devanagari shaping (D20).
 */
@Service
public class QrCodeService {

    public static final int DEFAULT_PNG_SIZE = 512;
    private static final int POSTER_QR_SIZE = 1024;
    private static final Color BRAND = new Color(0x13, 0x4E, 0x5E);
    private static final Color MUTED = new Color(0x55, 0x55, 0x55);
    private static final float MARGIN = 56;

    private final PdfFonts fonts;

    public QrCodeService(PdfFonts fonts) {
        this.fonts = fonts;
    }

    /** PNG of a QR code for {@code content}; medium error correction, the standard 4-module quiet zone. */
    public byte[] png(String content, int size) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                            EncodeHintType.MARGIN, 4,
                            EncodeHintType.CHARACTER_SET, "UTF-8"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException e) {
            throw new IllegalArgumentException("Cannot encode QR content", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Single-page A4 poster: bilingual call to action, optional subtitle (e.g. gym and branch
     * name), a large QR code, the URL in text for people who cannot scan, and numbered instructions.
     */
    public byte[] poster(PosterContent content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, MARGIN, MARGIN, 56, 48);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle(content.headline());
            document.addCreator("PulsePort");
            document.open();

            document.add(centered("PulsePort", 16, true, BRAND, 10));
            document.add(centered(content.headline(), 28, true, Color.BLACK, 2));
            if (hasText(content.headlineHindi())) {
                document.add(centered(content.headlineHindi(), 22, true, Color.BLACK, 10));
            }
            if (hasText(content.subtitle())) {
                document.add(centered(content.subtitle(), 16, false, MUTED, 14));
            }

            Image qr = Image.getInstance(png(content.url(), POSTER_QR_SIZE));
            qr.scaleToFit(300, 300);
            qr.setAlignment(Element.ALIGN_CENTER);
            document.add(qr);

            document.add(centered(content.url(), 8, false, MUTED, 16));

            for (int i = 0; i < content.instructions().size(); i++) {
                Paragraph line = fonts.paragraph((i + 1) + ".  " + content.instructions().get(i), 12, false, Color.BLACK);
                line.setSpacingAfter(5);
                line.setIndentationLeft(40);
                document.add(line);
            }

            document.add(centered("Scan. Join. Track. Thrive.", 12, false, BRAND, 0));
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Failed to build QR poster", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return out.toByteArray();
    }

    /** A line centred by its shaped width (D20), so Hindi lines are as centred as English ones. */
    private Paragraph centered(String text, float size, boolean bold, Color color, float spacingAfter) {
        Paragraph paragraph = fonts.centered(text, size, bold, color, PageSize.A4.getWidth() - 2 * MARGIN);
        paragraph.setSpacingAfter(spacingAfter);
        return paragraph;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
