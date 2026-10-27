package com.pulseport.membership;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** D70: receipt numbers come from plain SQL that H2 (the test profile) runs too, per gym, and survive a Gym save. */
@SpringBootTest
@ActiveProfiles("test")
// Its own in-memory database: another context of the test profile dropping the shared schema cannot affect it
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:receipt_numbers;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
class ReceiptNumbersH2Test {

    @Autowired private ReceiptNumbers receiptNumbers;
    @Autowired private GymRepository gymRepository;
    @Autowired private TransactionTemplate tx;

    private Gym gym() {
        return gymRepository.save(Gym.builder().name("Gym").ownerName("Owner")
                .email(UUID.randomUUID() + "@example.com").phone("9000000000").status(GymStatus.ACTIVE).build());
    }

    private String next(Gym gym) {
        return tx.execute(s -> receiptNumbers.next(gym.getId()));
    }

    private ReceiptNumbers.Payment record(Gym gym, BigDecimal amount, PaymentMode mode) {
        return tx.execute(s -> receiptNumbers.record(gym.getId(), amount, mode));
    }

    @Test
    @DisplayName("numbers count up per gym; a stale Gym save does not reset the counter")
    void perGym() {
        Gym a = gym();
        Gym b = gym();
        assertThat(next(a)).isEqualTo("R00001");
        assertThat(next(a)).isEqualTo("R00002");
        assertThat(next(b)).isEqualTo("R00001");
        a.setName("Renamed");
        gymRepository.save(a);
        assertThat(next(a)).isEqualTo("R00003");
    }

    @Test
    @DisplayName("only an amount above zero is a payment; its mode defaults to CASH")
    void payments() {
        Gym g = gym();
        assertThat(record(g, null, PaymentMode.UPI)).isEqualTo(ReceiptNumbers.Payment.NONE);
        assertThat(record(g, BigDecimal.ZERO, null)).isEqualTo(ReceiptNumbers.Payment.NONE);
        assertThat(record(g, BigDecimal.TEN, null))
                .isEqualTo(new ReceiptNumbers.Payment(PaymentMode.CASH, "R00001"));
        assertThat(record(g, BigDecimal.TEN, PaymentMode.BANK))
                .isEqualTo(new ReceiptNumbers.Payment(PaymentMode.BANK, "R00002"));
    }
}
