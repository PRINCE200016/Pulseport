package com.pulseport.common;

import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;

import java.sql.SQLTransientConnectionException;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseBusyHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void connectionPoolTimeoutBecomesRetryLater() {
        // What Spring throws when Hikari's connection-timeout expires while opening a transaction
        ResponseEntity<ApiResponse<Void>> response = handler.handleDatabaseBusy(new CannotCreateTransactionException(
                "Could not open JPA EntityManager", new SQLTransientConnectionException("Connection is not available")));

        assertThat(response.getStatusCode().value()).isEqualTo(429);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("5");
        assertThat(response.getBody().getErrorCode()).isEqualTo("RATE_LIMITED");
        assertThat(response.getBody().getMessage()).contains("busy");
    }

    @Test
    void queryTimeoutBecomesRetryLater() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleDatabaseBusy(new QueryTimeoutException("timeout"));

        assertThat(response.getStatusCode().value()).isEqualTo(429);
        assertThat(response.getBody().getErrorCode()).isEqualTo("RATE_LIMITED");
    }
}
