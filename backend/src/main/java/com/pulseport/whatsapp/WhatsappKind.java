package com.pulseport.whatsapp;

/** The staff reminder lists of M7.11 (D57); values of whatsapp_templates.kind and whatsapp_sends.kind. */
public enum WhatsappKind {
    /** Membership ends within the next days and is not renewed */
    RENEWAL_DUE,
    /** Membership ended in the last 30 days and is not renewed */
    EXPIRED,
    /** Birthday today, in the gym's time zone */
    BIRTHDAY,
    /** No log or check-in for a while */
    INACTIVE,
    /** Enquiry follow-up due today or overdue (needs the ENQUIRIES feature) */
    FOLLOW_UP,
    /** Not checked in for a few days although covered (the attendance KPI list, D77); one nudge a day */
    NOT_COMING
}
