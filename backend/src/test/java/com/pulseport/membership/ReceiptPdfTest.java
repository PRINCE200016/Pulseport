package com.pulseport.membership;

import com.pulseport.report.PdfFonts;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** D70: the receipt PDF in English and Hindi, with a Devanagari member name, and never a GST invoice. */
class ReceiptPdfTest {

    private static ReceiptPdf receiptPdf;

    @BeforeAll
    static void setUp() throws Exception {
        receiptPdf = new ReceiptPdf(new PdfFonts());
    }

    private static ReceiptPdf.Data data(String name, PaymentMode mode, boolean cancelled) {
        return new ReceiptPdf.Data("Iron Temple Gym", "Kothrud", "Paud Road, Pune", "9876543210", "R00042",
                LocalDate.of(2026, 10, 27), name, "ITG-0042", "Quarterly", LocalDate.of(2026, 10, 27),
                LocalDate.of(2027, 1, 24), new BigDecimal("12500.00"), mode, cancelled);
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            return new PDFTextStripper().getText(document);
        }
    }

    private static List<String> fonts(byte[] pdf) throws Exception {
        List<String> names = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            var resources = document.getPage(0).getResources();
            for (var name : resources.getFontNames()) {
                PDFont font = resources.getFont(name);
                names.add(font.getName());
            }
        }
        return names;
    }

    @Test
    void english() throws Exception {
        String text = text(receiptPdf.render(data("Rahul Sharma", PaymentMode.UPI, false), "en"));
        assertThat(text).contains("PAYMENT RECEIPT", "R00042", "Rahul Sharma", "ITG-0042", "Quarterly", "12,500.00", "UPI",
                "27 Oct 2026", "This is a payment receipt, not a GST tax invoice.");
        assertThat(text).doesNotContain("cancelled");
    }

    @Test
    void hindiWithDevanagariName() throws Exception {
        byte[] pdf = receiptPdf.render(data("राहुल शर्मा", PaymentMode.CASH, true), "hi");
        assertThat(fonts(pdf)).anyMatch(f -> f.contains("NotoSansDevanagari")).anyMatch(f -> f.contains("NotoSans-"));
        assertThat(text(pdf)).contains("R00042", "ITG-0042", "GST", "12,500.00");
    }

    @Test
    void earlierPaymentWithoutMode() throws Exception {
        String text = text(receiptPdf.render(data("Asha", null, true), "en"));
        assertThat(text).contains("Payment mode", "—", "This membership was cancelled.");
    }

    @Test
    void rupees() {
        assertThat(ReceiptPdf.rupees(new BigDecimal("150000"))).isEqualTo("₹1,50,000.00");
        assertThat(ReceiptPdf.rupees(new BigDecimal("12500.5"))).isEqualTo("₹12,500.50");
        assertThat(ReceiptPdf.rupees(new BigDecimal("999"))).isEqualTo("₹999.00");
        assertThat(ReceiptPdf.rupees(new BigDecimal("12345678"))).isEqualTo("₹1,23,45,678.00");
    }
}
