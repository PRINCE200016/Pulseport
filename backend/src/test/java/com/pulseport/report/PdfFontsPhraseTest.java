package com.pulseport.report;

import com.lowagie.text.Chunk;
import com.lowagie.text.Font;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.FontSelector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * D20 font fallback without FontSelector (M6.4): {@link PdfFonts#phrase} splits text into the same
 * Latin and Devanagari runs as OpenPDF's FontSelector, but stays fast enough for 3000-row reports.
 */
class PdfFontsPhraseTest {

    private static PdfFonts fonts;

    @BeforeAll
    static void setUp() {
        fonts = new PdfFonts();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Scan to join",
            "जुड़ने के लिए स्कैन करें",
            "Iron Temple – कोथरूड शाखा",
            "Rahul Sharma (राहुल) 98765 43210\nline two",
            " ", ""})
    void sameRunsAsFontSelector(String text) {
        Phrase ours = fonts.phrase(text, 10, true, Color.BLACK);
        Phrase reference = fontSelectorPhrase(text);

        assertThat(runs(ours)).isEqualTo(runs(reference));
        assertThat(ours.getLeading()).isEqualTo(10 * PdfFonts.LEADING_FACTOR);
    }

    @Test
    void joinersStayInTheDevanagariWord() {
        // क्‍ष with a zero-width joiner, and an English word with a ZWNJ: one chunk each
        Phrase hindi = fonts.phrase("क्‍ष", 10, false, Color.BLACK);
        Phrase english = fonts.phrase("ab‌cd", 10, false, Color.BLACK);

        assertThat(runs(hindi)).hasSize(1);
        assertThat(runs(hindi).get(0)).contains("Devanagari").endsWith("|क्‍ष");
        assertThat(runs(english)).hasSize(1);
    }

    @Test
    void thousandsOfCellsTakeWellUnderASecond() {
        fonts.phrase("warm up", 9, false, Color.BLACK);
        long start = System.nanoTime();
        for (int i = 0; i < 5000; i++) {
            fonts.phrase("PRF0001-M" + i + " सदस्य", 9, i % 2 == 0, Color.DARK_GRAY);
        }
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertThat(millis).as("5000 phrases in ms").isLessThan(1000);
    }

    /** The phrase FontSelector builds from the fonts our phrase used. */
    private static Phrase fontSelectorPhrase(String text) {
        Font latin = firstFont(fonts.phrase("a", 10, true, Color.BLACK));
        Font devanagari = firstFont(fonts.phrase("क", 10, true, Color.BLACK));
        FontSelector selector = new FontSelector();
        selector.addFont(latin);
        selector.addFont(devanagari);
        return selector.process(text);
    }

    private static Font firstFont(Phrase phrase) {
        return ((Chunk) phrase.getChunks().get(0)).getFont();
    }

    private static List<String> runs(Phrase phrase) {
        return phrase.getChunks().stream().map(Chunk.class::cast)
                .map(c -> c.getFont().getBaseFont().getPostscriptFontName() + "|" + c.getContent())
                .toList();
    }
}
