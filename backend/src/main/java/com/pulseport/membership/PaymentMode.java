package com.pulseport.membership;

/** How a membership was paid (D70). Null on payments recorded before Round 1 and when nothing was paid. */
public enum PaymentMode {
    CASH, UPI, CARD, BANK, OTHER
}
