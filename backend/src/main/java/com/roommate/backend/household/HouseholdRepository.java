package com.roommate.backend.household;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class HouseholdRepository {
    private final JdbcTemplate jdbc;

    public HouseholdRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public HouseholdView create(String name, String timeZone) {
        return jdbc.queryForObject("""
                INSERT INTO app_household (name, time_zone)
                VALUES (?, ?)
                RETURNING id, name, time_zone, created_at
                """, (row, rowNumber) -> new HouseholdView(
                row.getObject("id", UUID.class),
                row.getString("name"),
                row.getString("time_zone"),
                row.getTimestamp("created_at").toInstant()), name, timeZone);
    }

    public void addOwner(UUID householdId, UUID userId) {
        jdbc.update("""
                INSERT INTO household_member (user_id, household_id, user_role)
                VALUES (?, ?, 'owner')
                """, userId, householdId);
    }
}
