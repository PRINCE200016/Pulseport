package com.pulseport.enquiry;

/**
 * Enquiry pipeline (M7.2): NEW and FOLLOW_UP and TRIAL are open; JOINED and LOST are closed but can
 * be reopened to FOLLOW_UP. LOST needs a reason.
 */
public enum EnquiryStatus {
    NEW, FOLLOW_UP, TRIAL, JOINED, LOST;

    public boolean open() {
        return this == NEW || this == FOLLOW_UP || this == TRIAL;
    }
}
