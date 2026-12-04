package com.roommate.backend.household.chore;

import static com.roommate.backend.household.chore.CurrentHouseholdRepository.utc;

import com.roommate.backend.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
class ChoreRequests {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    ChoreRequests(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    // The caller holds the household lock for the entire transaction.
    <T> T once(UUID householdId, UUID actor, String operation, String key, Object payload,
               Class<T> type, Instant now, Supplier<T> action) {
        // clients that leave out the key get the usual write path
        if (key == null) return action.get();
        if (key.isBlank() || key.length() > 128) {
            throw CurrentHouseholdService.invalid("Idempotency-Key must contain 1 to 128 characters");
        }

        String hash = hash(json.writeValueAsString(payload));
        var saved = DataAccessUtils.optionalResult(jdbc.query("""
                SELECT request_hash, response FROM chore_request_result
                WHERE household_id = ? AND actor_id = ? AND operation = ? AND request_key = ? AND expires_at > ?
                """, (row, index) -> new SavedResult(row.getString("request_hash"), row.getString("response")),
                householdId, actor, operation, key, utc(now)));
        if (saved.isPresent()) {
            // a retry can replay the response only if it sent the same data
            if (!hash.equals(saved.get().hash())) {
                throw new ApiException(HttpStatus.CONFLICT, "Conflict", "Idempotency-Key was already used for different data");
            }
            return json.readValue(saved.get().response(), type);
        }

        T result = action.get();
        // an expired key can be reused even if the worker hasn't pruned it yet
        jdbc.update("""
                INSERT INTO chore_request_result
                    (household_id, actor_id, operation, request_key, request_hash, response, expires_at)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?)
                ON CONFLICT (household_id, actor_id, operation, request_key) DO UPDATE
                SET request_hash = excluded.request_hash, response = excluded.response, expires_at = excluded.expires_at
                """, householdId, actor, operation, key, hash, json.writeValueAsString(result),
                utc(now.plus(24, ChronoUnit.HOURS)));
        return result;
    }

    void prune(Instant now) {
        jdbc.update("DELETE FROM chore_request_result WHERE expires_at <= ?", utc(now));
    }

    private static String hash(String payload) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record SavedResult(String hash, String response) {}
}
