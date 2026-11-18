package com.roommate.backend.household.chore;

import static com.roommate.backend.household.chore.CurrentHouseholdRepository.utc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChoreNotifications {
    private final JdbcTemplate jdbc;

    ChoreNotifications(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void queueAssignment(UUID occurrenceId, UUID recipient, int dueVersion) {
        if (recipient != null) {
            jdbc.update("""
                    INSERT INTO chore_email_job (occurrence_id, recipient_id, kind, due_version)
                    VALUES (?, ?, 'ASSIGNMENT', ?) ON CONFLICT DO NOTHING
                    """, occurrenceId, recipient, dueVersion);
        }
    }

    void queueReminders(Instant now) {
        jdbc.update("""
                INSERT INTO chore_email_job (occurrence_id, recipient_id, kind, due_version)
                SELECT o.id, o.assignee_id, CASE WHEN o.due_date < ? THEN 'OVERDUE' ELSE 'DUE_SOON' END, o.due_version
                FROM app_chore_occurrence o JOIN app_chore c ON c.id = o.chore_id
                JOIN household_member m ON m.household_id = c.household_id AND m.user_id = o.assignee_id
                WHERE o.due_date <= ? AND o.completed_at IS NULL AND o.canceled_at IS NULL AND m.left_at IS NULL
                ON CONFLICT DO NOTHING
                """, utc(now), utc(now.plus(24, ChronoUnit.HOURS)));
    }

    Optional<Lease> claim(Instant now) {
        UUID token = UUID.randomUUID();
        return DataAccessUtils.optionalResult(jdbc.query("""
                WITH next_job AS (
                    SELECT id FROM chore_email_job
                    WHERE available_at <= ? AND (leased_until IS NULL OR leased_until <= ?)
                      AND delivered_at IS NULL AND suppressed_at IS NULL AND failed_at IS NULL
                    ORDER BY available_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE chore_email_job j SET lease_token = ?, leased_until = ?
                FROM next_job WHERE j.id = next_job.id RETURNING j.id
                """, (row, index) -> new Lease(row.getObject("id", UUID.class), token),
                utc(now), utc(now), token, utc(now.plusSeconds(60))));
    }

    Optional<Email> eligibleEmail(Lease lease, Instant now) {
        return DataAccessUtils.optionalResult(jdbc.query("""
                SELECT u.email, o.name, j.kind FROM chore_email_job j
                JOIN app_chore_occurrence o ON o.id = j.occurrence_id
                JOIN app_chore c ON c.id = o.chore_id
                JOIN app_user u ON u.id = j.recipient_id
                JOIN household_member m ON m.household_id = c.household_id AND m.user_id = u.id
                WHERE j.id = ? AND j.lease_token = ? AND o.assignee_id = u.id AND m.left_at IS NULL
                  AND o.completed_at IS NULL AND o.canceled_at IS NULL
                  AND ((j.kind = 'ASSIGNMENT' AND NOT EXISTS (
                         SELECT 1 FROM chore_email_job newer WHERE newer.occurrence_id = j.occurrence_id
                         AND newer.kind = 'ASSIGNMENT' AND newer.due_version > j.due_version
                       )) OR (j.kind <> 'ASSIGNMENT' AND o.due_version = j.due_version AND
                               (j.kind = 'OVERDUE' OR o.due_date >= ?)))
                """, (row, index) -> {
                    String subject = switch (row.getString("kind")) {
                        case "ASSIGNMENT" -> "New chore assignment";
                        case "DUE_SOON" -> "Chore due soon";
                        default -> "Chore overdue";
                    };
                    return new Email(row.getString("email"), subject, subject + ": " + row.getString("name"));
                }, lease.id(), lease.token(), utc(now)));
    }

    void finish(Lease lease, Instant now, Result result) {
        jdbc.update("""
                UPDATE chore_email_job SET lease_token = NULL, leased_until = NULL,
                    delivered_at = ?, suppressed_at = ?, failed_at = ?, available_at = ?
                WHERE id = ? AND lease_token = ?
                """, utc(result == Result.DELIVERED ? now : null), utc(result == Result.SUPPRESSED ? now : null),
                utc(result == Result.FAILED ? now : null), utc(now.plusSeconds(60)), lease.id(), lease.token());
    }

    record Lease(UUID id, UUID token) {}
    record Email(String to, String subject, String text) {}
    enum Result { DELIVERED, SUPPRESSED, FAILED, RETRY }
}
