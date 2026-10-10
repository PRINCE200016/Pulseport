package com.pulseport.report;

import com.lowagie.text.Font;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.FontSelector;
import com.lowagie.text.pdf.LayoutProcessor;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Embedded fonts for every generated PDF (master plan D20).
 *
 * <ul>
 *   <li>Noto Sans and Noto Sans Devanagari (SIL OFL), embedded as Identity-H subsets.</li>
 *   <li>Per-character fallback via {@link FontSelector}: Latin glyphs from Noto Sans, Devanagari
 *       from Noto Sans Devanagari, so mixed English and Hindi text renders in one phrase.</li>
 *   <li>Complex-script shaping via OpenPDF's {@link LayoutProcessor} (Java's OpenType layout), so
 *       matras and conjuncts are positioned correctly. "Actual text" is written as well, so Hindi
 *       stays selectable and searchable.</li>
 * </ul>
 *
 * <p>The layout processor only shapes fonts created from a readable file after it is enabled, so
 * the fonts are copied once from the classpath to a private temp directory and loaded from there.</p>
 */
@Component
public class PdfFonts {

    private static final String[] FILES = {
            "NotoSans-Regular.ttf", "NotoSans-Bold.ttf",
            "NotoSansDevanagari-Regular.ttf", "NotoSansDevanagari-Bold.ttf"};

    static {
        LayoutProcessor.enableKernLiga();
        LayoutProcessor.setWriteActualText();
    }

    private final BaseFont latinRegular;
    private final BaseFont latinBold;
    private final BaseFont devanagariRegular;
    private final BaseFont devanagariBold;

    public PdfFonts() {
        try {
            Path dir = Files.createTempDirectory("pulseport-fonts");
            dir.toFile().deleteOnExit();
            this.latinRegular = load(dir, FILES[0]);
            this.latinBold = load(dir, FILES[1]);
            this.devanagariRegular = load(dir, FILES[2]);
            this.devanagariBold = load(dir, FILES[3]);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load PDF fonts", e);
        }
    }

    /**
     * Line height as a multiple of the font size. Devanagari needs room above the headline for
     * vowel signs and below the baseline for nukta and lower matras.
     */
    static final float LEADING_FACTOR = 1.55f;

    /** Text in any mix of Latin and Devanagari, each character in the font that has its glyph. */
    public Phrase phrase(String text, float size, boolean bold, Color color) {
        FontSelector selector = new FontSelector();
        selector.addFont(new Font(bold ? latinBold : latinRegular, size, Font.NORMAL, color));
        selector.addFont(new Font(bold ? devanagariBold : devanagariRegular, size, Font.NORMAL, color));
        Phrase phrase = selector.process(text);
        // FontSelector leaves OpenPDF's fixed 16pt default leading, which makes large lines overlap.
        phrase.setLeading(size * LEADING_FACTOR);
        return phrase;
    }

    /**
     * A paragraph of {@link #phrase} text. Always use this instead of {@code new Paragraph(phrase)}:
     * a paragraph built from a FontSelector phrase defaults to Helvetica for its own spacing chunks,
     * which puts an unused, non-embedded Helvetica into the PDF.
     */
    public Paragraph paragraph(String text, float size, boolean bold, Color color) {
        Paragraph paragraph = new Paragraph(phrase(text, size, bold, color));
        paragraph.setFont(new Font(bold ? latinBold : latinRegular, size, Font.NORMAL, color));
        paragraph.setLeading(size * LEADING_FACTOR);
        return paragraph;
    }

    private static BaseFont load(Path dir, String name) throws IOException {
        Path target = dir.resolve(name);
        try (InputStream in = PdfFonts.class.getResourceAsStream("/fonts/" + name)) {
            if (in == null) {
                throw new IOException("Font resource /fonts/" + name + " is missing");
            }
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        target.toFile().deleteOnExit();
        return BaseFont.createFont(target.toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
    }
}
