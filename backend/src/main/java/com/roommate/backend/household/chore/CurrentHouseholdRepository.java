package com.roommate.backend.household.chore;

import com.roommate.backend.household.current.HouseholdMemberResponse;
import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CurrentHouseholdRepository {
    // if the user has several active households, current means the newest one
    private static final String CURRENT_HOUSEHOLD_ID_QUERY = """
            SELECT hm.household_id
            FROM household_member hm JOIN app_household h ON hm.household_id = h.id
            WHERE hm.user_id = ? AND hm.left_at IS NULL
            ORDER BY h.created_at DESC, h.id
            LIMIT 1
            """;

    private static final String OCCURRENCES = """
            SELECT c.id AS chore_id, c.creator_id, c.canceled_at IS NOT NULL AS series_canceled,
                   o.id, o.name, o.description, o.due_date,
                   o.assignee_id, u.username AS assignee_name, o.completed_at, o.canceled_at,
                   o.version, r.frequency, COALESCE(r.paused, FALSE) AS rotation_paused
            FROM app_chore_occurrence o
            JOIN app_chore c ON c.id = o.chore_id
            LEFT JOIN app_user u ON u.id = o.assignee_id
            LEFT JOIN chore_recurrence r ON r.chore_id = c.id AND r.enabled
            WHERE c.household_id = ?
            """;

    private final JdbcTemplate jdbc;

    public CurrentHouseholdRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<UUID> findCurrentHouseholdId(UUID userId) {
        return DataAccessUtils.optionalResult(jdbc.queryForList(CURRENT_HOUSEHOLD_ID_QUERY, UUID.class, userId));
    }

    Optional<ChoreScope> findScope(UUID householdId, UUID userId) {
        return DataAccessUtils.optionalResult(jdbc.query("""
                SELECT h.time_zone, hm.user_role FROM app_household h
                JOIN household_member hm ON hm.household_id = h.id
                WHERE h.id = ? AND hm.user_id = ? AND hm.left_at IS NULL
                """, (row, index) -> new ChoreScope(householdId, ZoneId.of(row.getString("time_zone")),
                row.getString("user_role")), householdId, userId));
    }

    // chore writes and the rotation worker take the same household row lock
    public Optional<ZoneId> lockHousehold(UUID householdId) {
        return DataAccessUtils.optionalResult(jdbc.query("""
                SELECT time_zone FROM app_household WHERE id = ? FOR UPDATE
                """, (row, index) -> ZoneId.of(row.getString(1)), householdId));
    }

    List<HouseholdMemberResponse> findCurrentMembers(UUID userId) {
        return findMembers(CURRENT_HOUSEHOLD_ID_QUERY, userId);
    }

    List<HouseholdMemberResponse> findMembers(UUID householdId) {
        return findMembers("SELECT CAST(? AS uuid)", householdId);
    }

    private List<HouseholdMemberResponse> findMembers(String householdQuery, UUID id) {
        return jdbc.query("""
                SELECT u.id, u.username FROM app_user u
                JOIN household_member hm ON u.id = hm.user_id
                WHERE hm.household_id = (%s) AND hm.left_at IS NULL
                ORDER BY u.username, u.id
                """.formatted(householdQuery), (row, index) -> new HouseholdMemberResponse(
                row.getObject("id", UUID.class), row.getString("username")), id);
    }

    public boolean isActiveMember(UUID householdId, UUID userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM household_member
                    WHERE household_id = ? AND user_id = ? AND left_at IS NULL)
                """, Boolean.class, householdId, userId));
    }

    UUID insertChore(UUID householdId, UUID creatorId, String name, String description) {
        return jdbc.queryForObject("""
                INSERT INTO app_chore (name, description, household_id, creator_id)
                VALUES (?, ?, ?, ?) RETURNING id
                """, UUID.class, name, description, householdId, creatorId);
    }

    public Optional<UUID> insertOccurrence(UUID choreId, Instant due, UUID assigneeId, Instant scheduledStart) {
        // copy the series text onto the occurrence so each task can be edited on its own
        // the scheduled start gives recurring tasks a stable key if the worker retries
        return DataAccessUtils.optionalResult(jdbc.queryForList("""
                INSERT INTO app_chore_occurrence (chore_id, name, description, due_date, assignee_id, scheduled_start)
                SELECT id, name, description, ?, ?, ? FROM app_chore WHERE id = ?
                ON CONFLICT (chore_id, scheduled_start) DO NOTHING RETURNING id
                """, UUID.class, utc(due), assigneeId, utc(scheduledStart), choreId));
    }

    List<Occurrence> findChores(UUID householdId, UUID assigneeId) {
        return jdbc.query(OCCURRENCES + """
                AND (CAST(? AS uuid) IS NULL OR o.assignee_id = ?)
                ORDER BY o.due_date ASC NULLS LAST, o.id
                """, (row, index) -> occurrence(row), householdId, assigneeId, assigneeId);
    }

    Optional<Occurrence> findOccurrence(UUID householdId, UUID occurrenceId) {
        return DataAccessUtils.optionalResult(jdbc.query(OCCURRENCES + " AND o.id = ?",
                (row, index) -> occurrence(row), householdId, occurrenceId));
    }

    List<Occurrence> findSeriesOccurrences(UUID householdId, UUID choreId) {
        // two rows are enough to tell the legacy completion path the series is ambiguous
        return jdbc.query(OCCURRENCES + " AND c.id = ? LIMIT 2",
                (row, index) -> occurrence(row), householdId, choreId);
    }

    Optional<Boolean> seriesCanceled(UUID householdId, UUID choreId) {
        return DataAccessUtils.optionalResult(jdbc.queryForList("""
                SELECT canceled_at IS NOT NULL FROM app_chore WHERE household_id = ? AND id = ?
                """, Boolean.class, householdId, choreId));
    }

    void edit(Occurrence original, String name, String description, Instant dueDate) {
        jdbc.update("""
                UPDATE app_chore_occurrence
                SET name = ?, description = ?, due_date = ?, version = version + 1
                WHERE id = ?
                """, name, description, utc(dueDate), original.id());
    }

    void assign(UUID occurrenceId, UUID assigneeId) {
        jdbc.update("""
                UPDATE app_chore_occurrence SET assignee_id = ?, version = version + 1 WHERE id = ?
                """, assigneeId, occurrenceId);
    }

    void setCompleted(UUID id, Instant time) {
        jdbc.update("""
                UPDATE app_chore_occurrence SET completed_at = ?, version = version + 1 WHERE id = ?
                """, utc(time), id);
    }

    void cancel(UUID id, Instant time) {
        jdbc.update("""
                UPDATE app_chore_occurrence SET canceled_at = ?, version = version + 1 WHERE id = ?
                """, utc(time), id);
    }

    void cancelUnfinishedSeries(UUID choreId, Instant time) {
        jdbc.update("UPDATE app_chore SET canceled_at = ? WHERE id = ?", utc(time), choreId);
        // leave completed tasks and their history intact when ending the series
        jdbc.update("""
                UPDATE app_chore_occurrence SET canceled_at = ?, version = version + 1
                WHERE chore_id = ? AND completed_at IS NULL AND canceled_at IS NULL
                """, utc(time), choreId);
    }

    void appendCompletion(Occurrence occurrence, UUID actor, Instant time, UUID undoOf) {
        // save the names as they were when the event happened
        jdbc.update("""
                INSERT INTO chore_completion_event
                    (occurrence_id, kind, actor_id, actor_name, assignee_name, chore_name, occurred_at, undo_of)
                SELECT ?, ?, u.id, u.username, ?, ?, ?, ? FROM app_user u WHERE u.id = ?
                """, occurrence.id(), undoOf == null ? "COMPLETE" : "UNDO", occurrence.assigneeName(),
                occurrence.name(), utc(time), undoOf, actor);
    }

    Optional<UUID> findActiveCompletion(UUID occurrenceId) {
        // an undo points back to the specific completion it reversed
        return DataAccessUtils.optionalResult(jdbc.queryForList("""
                SELECT e.id FROM chore_completion_event e
                WHERE e.occurrence_id = ? AND e.kind = 'COMPLETE'
                  AND NOT EXISTS (SELECT 1 FROM chore_completion_event u WHERE u.undo_of = e.id)
                ORDER BY e.occurred_at DESC, e.event_order DESC LIMIT 1
                """, UUID.class, occurrenceId));
    }

    List<CurrentHouseholdService.HistoryItem> history(UUID householdId) {
        return jdbc.query("""
                SELECT e.id, e.kind, e.chore_name, e.actor_name, e.assignee_name, e.occurred_at,
                       o.canceled_at IS NOT NULL AS canceled,
                       EXISTS (SELECT 1 FROM chore_completion_event u WHERE u.undo_of = e.id) AS undone
                FROM chore_completion_event e JOIN app_chore_occurrence o ON o.id = e.occurrence_id
                JOIN app_chore c ON c.id = o.chore_id WHERE c.household_id = ?
                ORDER BY e.occurred_at DESC, e.event_order DESC
                """, (row, i) -> new CurrentHouseholdService.HistoryItem(
                row.getObject("id", UUID.class), row.getString("kind"), row.getString("chore_name"),
                row.getString("actor_name"), row.getString("assignee_name"),
                row.getObject("occurred_at", OffsetDateTime.class), row.getBoolean("undone"),
                row.getBoolean("canceled")), householdId);
    }

    public static OffsetDateTime utc(Instant time) {
        return time == null ? null : time.atOffset(java.time.ZoneOffset.UTC);
    }

    private static Occurrence occurrence(ResultSet row) throws SQLException {
        String frequency = row.getString("frequency");
        return new Occurrence(row.getObject("id", UUID.class), row.getObject("chore_id", UUID.class),
                row.getObject("creator_id", UUID.class), row.getString("name"), row.getString("description"),
                row.getObject("due_date", OffsetDateTime.class), row.getObject("assignee_id", UUID.class),
                row.getString("assignee_name"), row.getObject("completed_at", OffsetDateTime.class),
                row.getObject("canceled_at", OffsetDateTime.class), row.getInt("version"),
                frequency == null ? RecurrenceFrequency.NONE : RecurrenceFrequency.valueOf(frequency),
                row.getBoolean("rotation_paused"), row.getBoolean("series_canceled"));
    }

    record Occurrence(UUID id, UUID choreId, UUID creatorId, String name, String description,
                      OffsetDateTime dueDate, UUID assigneeId, String assigneeName, OffsetDateTime completedAt,
                      OffsetDateTime canceledAt, int version, RecurrenceFrequency recurrence,
                      boolean rotationPaused, boolean seriesCanceled) {
        ChoreResponse view(Instant now) {
            return new ChoreResponse(choreId, id, name, description, dueDate, assigneeName, assigneeId, creatorId,
                    completedAt, canceledAt, status(now), version, recurrence, rotationPaused, seriesCanceled,
                    canUndo(now));
        }

        boolean canUndo(Instant now) {
            // the undo window closes exactly 24 hours after completion
            return canceledAt == null && completedAt != null
                    && now.isBefore(completedAt.toInstant().plus(Duration.ofHours(24)));
        }

        private String status(Instant now) {
            if (canceledAt != null) return "CANCELED";
            if (completedAt != null) return "COMPLETED";
            // unassigned chores show up as unassigned even when their due date has passed
            if (assigneeId == null) return "UNASSIGNED";
            if (dueDate != null && dueDate.toInstant().isBefore(now)) return "OVERDUE";
            return "OPEN";
        }
    }
}
