package com.roommate.backend.household.recurrence;

import static com.roommate.backend.household.chore.CurrentHouseholdRepository.utc;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RotationRepository {
    private final JdbcTemplate jdbc;

    RotationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Rule> find(UUID choreId) {
        return DataAccessUtils.optionalResult(jdbc.query("""
                SELECT * FROM chore_recurrence WHERE chore_id = ?
                """, (row, index) -> new Rule(choreId, RecurrenceFrequency.valueOf(row.getString("frequency")),
                row.getObject("anchor_local", LocalDateTime.class), row.getInt("next_period"),
                row.getObject("next_start", OffsetDateTime.class).toInstant(), row.getInt("due_offset_days"),
                Arrays.asList((UUID[]) row.getArray("member_ids").getArray()),
                row.getInt("next_member"), row.getBoolean("paused"), row.getBoolean("enabled")), choreId));
    }

    void save(Rule rule) {
        // the array order is the order people take their turns
        String members = rule.members().stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}"));
        jdbc.update("""
                INSERT INTO chore_recurrence
                    (chore_id, frequency, anchor_local, next_period, next_start, due_offset_days,
                     member_ids, next_member, paused, enabled)
                VALUES (?, ?, ?, ?, ?, ?, CAST(? AS uuid[]), ?, ?, ?)
                ON CONFLICT (chore_id) DO UPDATE SET
                    frequency = excluded.frequency, anchor_local = excluded.anchor_local,
                    next_period = excluded.next_period, next_start = excluded.next_start,
                    due_offset_days = excluded.due_offset_days, member_ids = excluded.member_ids,
                    next_member = excluded.next_member, paused = excluded.paused, enabled = excluded.enabled
                """, rule.choreId(), rule.frequency().name(), rule.anchor(), rule.nextPeriod(), utc(rule.nextStart()),
                rule.dueOffsetDays(), members, rule.nextMember(), rule.paused(), rule.enabled());
    }

    void disable(UUID choreId) {
        jdbc.update("UPDATE chore_recurrence SET enabled = FALSE WHERE chore_id = ?", choreId);
    }

    List<Target> findWork(Instant now, int limit) {
        // a departed member gets picked up even when the next start is still in the future
        return jdbc.query("""
                SELECT r.chore_id, c.household_id FROM chore_recurrence r
                JOIN app_chore c ON c.id = r.chore_id
                WHERE r.enabled AND ((NOT r.paused AND r.next_start <= ?) OR EXISTS (
                    SELECT 1 FROM unnest(r.member_ids) AS rotation_member(user_id)
                    WHERE NOT EXISTS (SELECT 1 FROM household_member m WHERE m.household_id = c.household_id
                                      AND m.user_id = rotation_member.user_id AND m.left_at IS NULL)
                ))
                ORDER BY r.next_start, r.chore_id LIMIT ?
                """, (row, index) -> new Target(row.getObject("household_id", UUID.class),
                row.getObject("chore_id", UUID.class)), utc(now), limit);
    }

    List<UUID> householdsWithDepartedAssignees(int limit) {
        return jdbc.queryForList("""
                SELECT DISTINCT c.household_id
                FROM app_chore_occurrence o JOIN app_chore c ON c.id = o.chore_id
                WHERE o.assignee_id IS NOT NULL AND o.completed_at IS NULL AND o.canceled_at IS NULL
                  AND NOT EXISTS (SELECT 1 FROM household_member m WHERE m.household_id = c.household_id
                                  AND m.user_id = o.assignee_id AND m.left_at IS NULL)
                ORDER BY c.household_id LIMIT ?
                """, UUID.class, limit);
    }

    void clearDepartedAssignments(UUID householdId) {
        // only open tasks lose their assignee when someone leaves
        jdbc.update("""
                UPDATE app_chore_occurrence o SET assignee_id = NULL, version = version + 1,
                    due_version = due_version + 1
                FROM app_chore c
                WHERE c.household_id = ? AND c.id = o.chore_id AND o.assignee_id IS NOT NULL
                  AND o.completed_at IS NULL AND o.canceled_at IS NULL
                  AND NOT EXISTS (SELECT 1 FROM household_member m WHERE m.household_id = c.household_id
                                  AND m.user_id = o.assignee_id AND m.left_at IS NULL)
                """, householdId);
    }

    record Target(UUID householdId, UUID choreId) {}

    public record Rule(UUID choreId, RecurrenceFrequency frequency, LocalDateTime anchor, int nextPeriod,
                Instant nextStart, int dueOffsetDays, List<UUID> members, int nextMember,
                boolean paused, boolean enabled) {}
}
