package com.pulseport.datarights;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hard delete of a DELETED gym's data (spec 4.9 step 4/5, M6.2): every row of every table in
 * {@link TenantTables#DELETE_ORDER}, plus the password-reset codes of its users' emails. Sessions and
 * set-password links go with their user rows (ON DELETE CASCADE). The audit trail is kept.
 *
 * <p>Rows are deleted in batches of {@link #BATCH_SIZE}, each batch in its own short transaction, so
 * a large gym never hits the 10 s query or 30 s transaction limits (D24) and an interrupted purge
 * simply continues next time: the gym stays DELETED with purged_at null until the last step, which
 * wipes the gym row's contact details (the row itself stays as a tombstone for the audit trail)
 * and sets purged_at.</p>
 */
@Service
@Slf4j
public class GymPurgeService {

    static final int BATCH_SIZE = 5000;

    /** Published after the purge so other modules can clean up outside the database (e.g. the logo). */
    public record GymPurged(Long gymId) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate batch;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public GymPurgeService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, Clock clock,
                           ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.batch = new TransactionTemplate(transactionManager);
        this.batch.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.events = events;
    }

    /**
     * Deletes the gym's rows. Only for a gym already in status DELETED (checked again at the end).
     *
     * @return rows deleted per table, in delete order
     */
    public Map<String, Integer> purge(Long gymId) {
        String status = jdbc.query("SELECT status FROM gyms WHERE id = ?", rs -> rs.next() ? rs.getString(1) : null, gymId);
        if (!"DELETED".equals(status)) {
            throw new IllegalStateException("Gym " + gymId + " is " + status + "; only a DELETED gym can be purged");
        }
        Map<String, Integer> deleted = new LinkedHashMap<>();
        for (TenantTables.TenantTable table : TenantTables.DELETE_ORDER) {
            if (table.name().equals("users")) {
                deleted.put("password_reset_otps", inTransaction(() -> jdbc.update("DELETE FROM password_reset_otps "
                        + "WHERE LOWER(email) IN (SELECT LOWER(email) FROM users WHERE gym_id = ?)", gymId)));
            }
            String sql = "DELETE FROM " + table.name() + " WHERE " + table.key() + " IN (SELECT " + table.key() + " FROM "
                    + table.name() + " WHERE gym_id = ? LIMIT " + BATCH_SIZE + ")";
            int total = 0;
            int n;
            do {
                n = inTransaction(() -> jdbc.update(sql, gymId));
                total += n;
            } while (n == BATCH_SIZE);
            deleted.put(table.name(), total);
        }
        int finished = inTransaction(() -> jdbc.update("""
                UPDATE gyms SET owner_name = 'Deleted', email = 'deleted-gym-' || id || '@deleted.invalid', phone = '0000000000',
                    address = NULL, city = NULL, state = NULL, rejection_reason = NULL, purged_at = ?
                WHERE id = ? AND status = 'DELETED'""", Timestamp.from(clock.instant()), gymId));
        if (finished != 1) {
            throw new IllegalStateException("Gym " + gymId + " is not DELETED; purge not completed");
        }
        events.publishEvent(new GymPurged(gymId));
        log.info("Gym {} purged: {}", gymId, deleted);
        return deleted;
    }

    private int inTransaction(java.util.function.IntSupplier work) {
        Integer n = batch.execute(tx -> work.getAsInt());
        return n == null ? 0 : n;
    }
}
