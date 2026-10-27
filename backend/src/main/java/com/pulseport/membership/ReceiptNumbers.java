package com.pulseport.membership;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Receipt numbers and payment modes of membership payments (D70). The number is per gym and comes
 * from gyms.next_receipt_no: the UPDATE takes the gym row lock until the transaction ends, so two
 * payments at the same moment wait for each other and never get the same number (no max() + 1).
 * Plain SQL that runs on PostgreSQL and H2. A rolled-back payment leaves a gap, which is fine.
 */
@Component
@RequiredArgsConstructor
public class ReceiptNumbers {

    private final EntityManager entityManager;

    /** Mode and receipt for a payment: only an amount above zero is a payment; its mode defaults to CASH. */
    public record Payment(PaymentMode mode, String receiptNo) {
        static final Payment NONE = new Payment(null, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Payment record(Long gymId, BigDecimal amount, PaymentMode mode) {
        if (amount == null || amount.signum() <= 0) return Payment.NONE;
        return new Payment(mode != null ? mode : PaymentMode.CASH, next(gymId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(Long gymId) {
        entityManager.createNativeQuery("UPDATE gyms SET next_receipt_no = next_receipt_no + 1 WHERE id = :gymId")
                .setParameter("gymId", gymId).executeUpdate();
        Number allocated = (Number) entityManager.createNativeQuery("SELECT next_receipt_no - 1 FROM gyms WHERE id = :gymId")
                .setParameter("gymId", gymId).getSingleResult();
        return format(allocated.longValue());
    }

    /** R00001, R00002 ... (wider once past 99999). */
    static String format(long number) {
        return "R" + String.format("%05d", number);
    }
}
