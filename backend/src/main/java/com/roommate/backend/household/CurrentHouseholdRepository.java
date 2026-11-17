package com.roommate.backend.household;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CurrentHouseholdRepository {
    private static final String CURRENT_HOUSEHOLD_ID_QUERY = """
            SELECT hm.household_id
            FROM household_member hm
            JOIN app_household h ON hm.household_id = h.id
            WHERE hm.user_id = ? AND hm.left_at IS NULL
            ORDER BY h.created_at DESC
            LIMIT 1
            """;

    private final JdbcTemplate jdbc;

    public CurrentHouseholdRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public UUID getCurrentHouseholdId(UUID userId) {
        return jdbc.queryForObject(CURRENT_HOUSEHOLD_ID_QUERY, UUID.class, userId);
    }

    public List<HouseholdMemberResponse> findCurrentMembers(UUID userId) {
        return jdbc.query("""
                SELECT u.id, u.username
                FROM app_user u
                JOIN household_member hm ON u.id = hm.user_id
                WHERE hm.household_id = (%s) AND hm.left_at IS NULL
                """.formatted(CURRENT_HOUSEHOLD_ID_QUERY), (row, rowNumber) -> new HouseholdMemberResponse(
                row.getObject("id", UUID.class), row.getString("username")), userId);
    }

    public UUID insertChore(UUID householdId, String name, String description) {
        return jdbc.queryForObject("""
                INSERT INTO app_chore (name, description, household_id)
                VALUES (?, ?, ?)
                RETURNING id
                """, UUID.class, name, description, householdId);
    }

    public void insertChoreOccurrence(UUID choreId, LocalDateTime dueDate, UUID assigneeId) {
        jdbc.update("""
                INSERT INTO app_chore_occurrence (chore_id, due_date, assignee_id)
                VALUES (?, ?, ?)
                """, choreId, dueDate, assigneeId);
    }

    public List<ChoreResponse> findChores(UUID householdId) {
        return jdbc.query("""
                SELECT c.id, c.name, c.description, o.due_date, o.completed_at,
                       u.username AS assignee_name
                FROM app_chore c
                LEFT JOIN app_chore_occurrence o ON c.id = o.chore_id
                LEFT JOIN app_user u ON o.assignee_id = u.id
                WHERE c.household_id = ?
                ORDER BY o.due_date ASC NULLS LAST
                """, (row, rowNumber) -> new ChoreResponse(
                row.getObject("id", UUID.class),
                row.getString("name"),
                row.getString("description"),
                row.getObject("due_date", OffsetDateTime.class),
                row.getString("assignee_name"),
                row.getObject("completed_at", OffsetDateTime.class)), householdId);
    }

    public void markChoreOccurrencesComplete(UUID choreId) {
        jdbc.update("""
                UPDATE app_chore_occurrence
                SET completed_at = CURRENT_TIMESTAMP
                WHERE chore_id = ?
                """, choreId);
    }
}
