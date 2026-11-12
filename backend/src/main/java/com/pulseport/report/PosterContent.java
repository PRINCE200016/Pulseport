package com.pulseport.report;

import java.util.List;

/**
 * Text of a printable QR poster. Any field may mix English and Devanagari.
 *
 * @param headline      main call to action in English, e.g. "Scan to join"
 * @param headlineHindi the same call to action in Hindi, printed below it
 * @param subtitle      e.g. gym and branch name; optional
 * @param url           the URL encoded in the QR, also printed for people who cannot scan
 * @param instructions  numbered steps printed under the QR
 */
public record PosterContent(String headline, String headlineHindi, String subtitle, String url,
                            List<String> instructions) {

    /** The branch join poster (M2.x): the same text for owners, Branch Admins and the Platform Admin (D96). */
    public static PosterContent join(String gymAndBranch, String url) {
        return new PosterContent("Scan to join", "जुड़ने के लिए स्कैन करें", gymAndBranch, url,
                List.of("Open your phone camera / अपने फ़ोन का कैमरा खोलें",
                        "Scan the QR code / QR कोड स्कैन करें",
                        "Fill the form and wait for approval / फ़ॉर्म भरें और मंज़ूरी का इंतज़ार करें"));
    }
}
