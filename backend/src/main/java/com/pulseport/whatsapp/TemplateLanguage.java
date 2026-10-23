package com.pulseport.whatsapp;

/** Languages of the WhatsApp templates (the product's UI languages, D20). */
public enum TemplateLanguage {
    ENGLISH,
    HINDI;

    /** A member's UI language code ("hi", "en") as a template language; English when unknown. */
    public static TemplateLanguage ofUiLanguage(String code) {
        return code != null && code.toLowerCase().startsWith("hi") ? HINDI : ENGLISH;
    }
}
