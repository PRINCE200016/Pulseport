package com.pulseport.welcome;

import org.springframework.web.util.HtmlUtils;

import java.util.List;

/**
 * Branded HTML for transactional emails (W3): a 600 px table layout with inline styles, which is
 * what email clients render reliably. Every piece of text and every URL is escaped here; links are
 * only http(s), so gym-entered text can never inject markup or script.
 */
public final class EmailHtml {

    private static final String HARBOUR = "#0D4A5E";
    private static final String PULSE = "#C7253E";
    private static final String TEXT = "#1B2A30";
    private static final String MUTED = "#5B6B72";

    private final StringBuilder content = new StringBuilder();
    private final String preheader;
    private final String brand;
    private final String logoUrl;

    private EmailHtml(String preheader, String brand, String logoUrl) {
        this.preheader = preheader;
        this.brand = brand;
        this.logoUrl = logoUrl;
    }

    /**
     * @param brand   the name in the header band: the gym's, or "PulsePort"
     * @param logoUrl the gym's logo (HTTPS) or null for a text header
     */
    public static EmailHtml start(String preheader, String brand, String logoUrl) {
        return new EmailHtml(preheader, brand, logoUrl);
    }

    public EmailHtml heading(String text) {
        content.append("<h1 style=\"margin:0 0 12px;font-size:22px;line-height:28px;color:").append(TEXT).append(";\">")
                .append(esc(text)).append("</h1>");
        return this;
    }

    public EmailHtml paragraph(String text) {
        content.append("<p style=\"margin:0 0 12px;font-size:15px;line-height:22px;color:").append(TEXT).append(";\">")
                .append(esc(text).replace("\n", "<br>")).append("</p>");
        return this;
    }

    /** A quoted note in someone's own words, e.g. the gym's welcome message. */
    public EmailHtml quote(String text) {
        content.append("<p style=\"margin:0 0 16px;padding:12px 16px;border-left:3px solid ").append(PULSE)
                .append(";background:#F5F7F8;font-size:15px;line-height:22px;font-style:italic;color:").append(TEXT).append(";\">")
                .append(esc(text).replace("\n", "<br>")).append("</p>");
        return this;
    }

    /** Label-value rows in a light card. */
    public EmailHtml facts(List<String[]> rows) {
        content.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"margin:0 0 16px;border:1px solid #DCE3E6;border-radius:8px;background:#FFFFFF;\">");
        for (String[] row : rows) {
            content.append("<tr><td style=\"padding:8px 12px;font-size:13px;color:").append(MUTED).append(";width:40%;\">")
                    .append(esc(row[0])).append("</td><td style=\"padding:8px 12px;font-size:14px;font-weight:bold;color:")
                    .append(TEXT).append(";\">").append(esc(row[1])).append("</td></tr>");
        }
        content.append("</table>");
        return this;
    }

    public EmailHtml numbered(List<String> steps) {
        content.append("<ol style=\"margin:0 0 16px;padding-left:20px;font-size:15px;line-height:22px;color:").append(TEXT).append(";\">");
        steps.forEach(s -> content.append("<li style=\"margin:0 0 6px;\">").append(esc(s)).append("</li>"));
        content.append("</ol>");
        return this;
    }

    public EmailHtml button(String label, String url) {
        if (!isWebUrl(url)) {
            return this;
        }
        content.append("<p style=\"margin:8px 0 20px;\"><a href=\"").append(esc(url)).append("\" style=\"display:inline-block;")
                .append("padding:12px 22px;border-radius:8px;background:").append(HARBOUR)
                .append(";color:#FFFFFF;font-size:15px;font-weight:bold;text-decoration:none;\">").append(esc(label)).append("</a></p>");
        return this;
    }

    public EmailHtml small(String text) {
        content.append("<p style=\"margin:0 0 12px;font-size:13px;line-height:19px;color:").append(MUTED).append(";\">")
                .append(esc(text)).append("</p>");
        return this;
    }

    /**
     * The finished document with the PulsePort footer: a short line about PulsePort and a link to
     * the site (with the gym's referral code when there is one).
     */
    public String finish(String footerText, String footerLinkLabel, String footerUrl) {
        StringBuilder html = new StringBuilder(content.length() + 2048);
        html.append("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\">")
                .append("<title>").append(esc(brand)).append("</title></head>")
                .append("<body style=\"margin:0;padding:0;background:#EEF2F3;font-family:Arial,Helvetica,sans-serif;\">")
                .append("<span style=\"display:none;max-height:0;overflow:hidden;\">").append(esc(preheader)).append("</span>")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\" style=\"padding:24px 12px;\">")
                .append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:600px;width:100%;")
                .append("background:#FFFFFF;border-radius:12px;overflow:hidden;\">")
                .append("<tr><td style=\"padding:20px 24px;background:").append(HARBOUR).append(";\">");
        if (isWebUrl(logoUrl)) {
            html.append("<img src=\"").append(esc(logoUrl)).append("\" alt=\"\" height=\"40\" style=\"height:40px;max-width:160px;")
                    .append("vertical-align:middle;border-radius:6px;background:#FFFFFF;margin-right:12px;\">");
        }
        html.append("<span style=\"font-size:20px;font-weight:bold;color:#FFFFFF;vertical-align:middle;\">").append(esc(brand))
                .append("</span></td></tr>")
                .append("<tr><td style=\"padding:24px;\">").append(content).append("</td></tr>")
                .append("<tr><td style=\"padding:16px 24px;background:#F5F7F8;border-top:1px solid #DCE3E6;\">")
                .append("<p style=\"margin:0 0 6px;font-size:12px;line-height:18px;color:").append(MUTED).append(";\">")
                .append(esc(footerText)).append("</p>");
        if (isWebUrl(footerUrl)) {
            html.append("<a href=\"").append(esc(footerUrl)).append("\" style=\"font-size:12px;font-weight:bold;color:").append(HARBOUR)
                    .append(";\">").append(esc(footerLinkLabel)).append("</a>");
        }
        html.append("</td></tr></table></td></tr></table></body></html>");
        return html.toString();
    }

    static boolean isWebUrl(String url) {
        return url != null && (url.startsWith("https://") || url.startsWith("http://")) && !url.contains("\"") && !url.contains(" ");
    }

    static String esc(String text) {
        return text == null ? "" : HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
