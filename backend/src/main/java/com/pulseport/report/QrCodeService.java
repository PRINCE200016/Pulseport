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
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/**
 * QR images (ZXing) and printable A4 QR posters (OpenPDF). Nothing is stored: files are generated
 * on request (D19, no binaries in the database).
 */
@Service
public class QrCodeService {

    public static final int DEFAULT_PNG_SIZE = 512;
    private static final int POSTER_QR_SIZE = 1024;
    private static final Color BRAND = new Color(0x13, 0x4E, 0x5E);
    private static final Color MUTED = new Color(0x55, 0x55, 0x55);

    /** PNG of a QR code for {@code content}; medium error correction, quiet zone of 2 modules. */
    public byte[] png(String content, int size) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                            EncodeHintType.MARGIN, 2,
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
     * Single-page A4 poster: title, subtitle, a large QR code, the URL in text (for people who
     * cannot scan) and numbered instructions.
     */
    public byte[] poster(String title, String subtitle, String url, List<String> instructions) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 56, 56, 64, 56);
        try {
            PdfWriter.getInstance(document, out);
            document.addTitle(title);
            document.addCreator("PulsePort");
            document.open();

            document.add(centered("PulsePort", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, BRAND), 4));
            document.add(centered(title, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 28, Color.BLACK), 6));
            if (subtitle != null && !subtitle.isBlank()) {
                document.add(centered(subtitle, FontFactory.getFont(FontFactory.HELVETICA, 14, MUTED), 18));
            }

            Image qr = Image.getInstance(png(url, POSTER_QR_SIZE));
            qr.scaleToFit(320, 320);
            qr.setAlignment(Element.ALIGN_CENTER);
            document.add(qr);

            document.add(centered(url, FontFactory.getFont(FontFactory.COURIER, 9, MUTED), 20));

            Font step = FontFactory.getFont(FontFactory.HELVETICA, 13, Color.BLACK);
            for (int i = 0; i < instructions.size(); i++) {
                Paragraph line = new Paragraph((i + 1) + ".  " + instructions.get(i), step);
                line.setSpacingAfter(6);
                line.setIndentationLeft(40);
                document.add(line);
            }

            document.add(centered("Scan. Join. Track. Thrive.",
                    FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 12, BRAND), 0));
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Failed to build QR poster", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return out.toByteArray();
    }

    private static Paragraph centered(String text, Font font, float spacingAfter) {
        Paragraph paragraph = new Paragraph(text, font);
        paragraph.setAlignment(Element.ALIGN_CENTER);
        paragraph.setSpacingAfter(spacingAfter);
        return paragraph;
    }
}
