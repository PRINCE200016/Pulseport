package com.pulseport.report;

import com.lowagie.text.Chunk;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.FontSelector;
import com.lowagie.text.pdf.LayoutProcessor;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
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
 *
 * <p>Centred lines use {@link #centered}: OpenPDF centres a line by the widths of the unshaped
 * characters, but shaping merges Devanagari conjuncts and matras, so the printed Hindi line is
 * narrower and ends up right of centre. The helper measures the shaped text with the same Java
 * layout engine that shapes it, and indents the line by half the remaining space (D20).</p>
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
    // The same font files as java.awt fonts, for measuring shaped text
    private final java.awt.Font awtLatinRegular;
    private final java.awt.Font awtLatinBold;
    private final java.awt.Font awtDevanagariRegular;
    private final java.awt.Font awtDevanagariBold;

    private static final FontRenderContext MEASURE = new FontRenderContext(null, false, true);

    public PdfFonts() {
        try {
            Path dir = Files.createTempDirectory("pulseport-fonts");
            dir.toFile().deleteOnExit();
            Path[] paths = new Path[FILES.length];
            for (int i = 0; i < FILES.length; i++) {
                paths[i] = copy(dir, FILES[i]);
            }
            this.latinRegular = baseFont(paths[0]);
            this.latinBold = baseFont(paths[1]);
            this.devanagariRegular = baseFont(paths[2]);
            this.devanagariBold = baseFont(paths[3]);
            this.awtLatinRegular = awtFont(paths[0]);
            this.awtLatinBold = awtFont(paths[1]);
            this.awtDevanagariRegular = awtFont(paths[2]);
            this.awtDevanagariBold = awtFont(paths[3]);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load PDF fonts", e);
        }
    }

    /**
     * Line height as a multiple of the font size. Devanagari needs room above the headline for
     * vowel signs and below the baseline for nukta and lower matras.
     */
    static final float LEADING_FACTOR = 1.55f;

    private static final int ZWNJ = 0x200C;
    private static final int ZWJ = 0x200D;

    /** Text in any mix of Latin and Devanagari, each character in the font that has its glyph. */
    public Phrase phrase(String text, float size, boolean bold, Color color) {
        Font latin = new Font(bold ? latinBold : latinRegular, size, Font.NORMAL, color);
        Font devanagari = new Font(bold ? devanagariBold : devanagariRegular, size, Font.NORMAL, color);
        // Same runs as FontSelector.process, built here because every new FontSelector re-registers
        // and re-parses the font files (FontFactory.register), about 30 ms per call: minutes for a
        // 3000-row report (M6.4).
        Phrase phrase = new Phrase();
        StringBuilder run = new StringBuilder();
        Font runFont = null;
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (codePoint == '\n' || codePoint == '\r') {
                run.appendCodePoint(codePoint);
                continue;
            }
            // Both fonts have the zero-width joiners; one inside a Devanagari word must stay in that
            // run, or the word is split into two chunks and its conjunct is not shaped.
            boolean joiner = codePoint == ZWNJ || codePoint == ZWJ;
            Font font = joiner && runFont != null ? runFont
                    : latin.getBaseFont().charExists(codePoint) ? latin
                    : devanagari.getBaseFont().charExists(codePoint) ? devanagari : null;
            if (font == null) {
                continue; // no glyph in either font: dropped, as FontSelector does
            }
            if (font != runFont && run.length() > 0) {
                phrase.add(new Chunk(run.toString(), runFont == null ? font : runFont));
                run.setLength(0);
            }
            runFont = font;
            run.appendCodePoint(codePoint);
        }
        if (run.length() > 0) {
            phrase.add(new Chunk(run.toString(), runFont == null ? latin : runFont));
        }
        // A plain Phrase has OpenPDF's fixed 16pt default leading, which makes large lines overlap.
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

    /**
     * A single line centred within {@code width} points by its shaped width. Text too wide for one
     * line falls back to OpenPDF's own centring, which is then the only option.
     */
    public Paragraph centered(String text, float size, boolean bold, Color color, float width) {
        Paragraph paragraph = paragraph(text, size, bold, color);
        float textWidth = shapedWidth(text, size, bold);
        if (textWidth < width) {
            paragraph.setAlignment(Element.ALIGN_LEFT);
            paragraph.setIndentationLeft((width - textWidth) / 2);
        } else {
            paragraph.setAlignment(Element.ALIGN_CENTER);
        }
        return paragraph;
    }

    /**
     * Width in points of {@code text} as it will be printed: split into runs by the font that has
     * each character (as {@link FontSelector} does), each run shaped by Java's layout engine.
     */
    public float shapedWidth(String text, float size, boolean bold) {
        BaseFont latin = bold ? latinBold : latinRegular;
        java.awt.Font awtLatin = (bold ? awtLatinBold : awtLatinRegular).deriveFont(size);
        java.awt.Font awtDevanagari = (bold ? awtDevanagariBold : awtDevanagariRegular).deriveFont(size);
        float width = 0;
        int runStart = 0;
        java.awt.Font runFont = null;
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            boolean staysInRun = Character.isWhitespace(codePoint) || codePoint == ZWNJ || codePoint == ZWJ;
            java.awt.Font font = staysInRun && runFont != null ? runFont
                    : latin.charExists(codePoint) ? awtLatin : awtDevanagari;
            if (runFont != null && font != runFont) {
                width += advance(runFont, text, runStart, i);
                runStart = i;
            }
            runFont = font;
            i += Character.charCount(codePoint);
        }
        if (runFont != null) {
            width += advance(runFont, text, runStart, text.length());
        }
        return width;
    }

    private static float advance(java.awt.Font font, String text, int start, int end) {
        char[] chars = text.toCharArray();
        return (float) font.layoutGlyphVector(MEASURE, chars, start, end, java.awt.Font.LAYOUT_LEFT_TO_RIGHT)
                .getLogicalBounds().getWidth();
    }

    private static Path copy(Path dir, String name) throws IOException {
        Path target = dir.resolve(name);
        try (InputStream in = PdfFonts.class.getResourceAsStream("/fonts/" + name)) {
            if (in == null) {
                throw new IOException("Font resource /fonts/" + name + " is missing");
            }
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        target.toFile().deleteOnExit();
        return target;
    }

    private static BaseFont baseFont(Path file) throws IOException {
        return BaseFont.createFont(file.toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
    }

    private static java.awt.Font awtFont(Path file) throws IOException {
        try {
            return java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, file.toFile());
        } catch (FontFormatException e) {
            throw new IOException("Font " + file.getFileName() + " is not a TrueType font", e);
        }
    }
}
