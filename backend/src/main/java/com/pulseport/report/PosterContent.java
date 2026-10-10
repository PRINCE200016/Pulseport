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
                            List<String> instructions) {}
