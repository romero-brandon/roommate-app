package com.roommate.backend.household;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    public record InvitationLookup(UUID householdId, boolean revoked, boolean expired) {}

    public String findActiveRole(UUID householdId, UUID userId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT user_role FROM household_member
            WHERE household_id = ? AND user_id = ? AND left_at IS NULL
            """, householdId, userId);

        if (rows.isEmpty()) {
            return null;
        }
        return (String)rows.get(0).get("user_role");
    }

    public boolean hasMembershipRow(UUID householdId, UUID userId) {
        Integer count = jdbc.queryForObject("""
            SELECT count(*) FROM household_member
            WHERE household_id = ? AND user_id = ?
            """, Integer.class, householdId, userId);
        
        if (count == null) {
            return false;
        }
        return count > 0;
    }   

    public void addMember(UUID householdId, UUID userId) {
        jdbc.update("""
            INSERT INTO household_member (user_id, household_id, user_role)
            VALUES (?, ?, 'member')
            """, userId, householdId);
    }

    public void reactivateMember(UUID householdId, UUID userId) { 
        jdbc.update("""
            UPDATE household_member
            SET left_at = NULL, user_role = 'member', joined_at = now()
            WHERE household_id = ? AND user_id = ?
            """,  householdId, userId);
    }

    public UUID createInvitation(UUID householdId, UUID createdBy, String codeHash, Instant expiresAt) {
        return jdbc.queryForObject("""
            INSERT INTO app_invitation (household_id, created_by, code_hash, expires_at)
            VALUES (?, ?, ?, ?)
            RETURNING id
            """, UUID.class, householdId, createdBy, codeHash, Timestamp.from(expiresAt));
    }
    
    public InvitationLookup findInvitationByHash(String codeHash) { 
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT household_id, (revoked_at IS NOT NULL) AS revoked, (expires_at < now()) AS expired
            FROM app_invitation
            WHERE code_hash = ?
            """, codeHash);
        
        if (rows.isEmpty()) {
            return null;
        }

        Map<String, Object> row = rows.get(0);
        return new InvitationLookup((UUID)row.get("household_id"), (Boolean)row.get("revoked"), (Boolean)row.get("expired"));
    }

    public int revokeInvitation(UUID householdId, UUID invitationId) {
        return jdbc.update("""
            UPDATE app_invitation SET revoked_at = now()
            WHERE id = ? AND household_id = ? AND revoked_at IS NULL
            """, invitationId, householdId);
    }

    public List<HouseholdSummary> listForUser(UUID userId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT h.id, h.name, h.time_zone, hm.user_role
            FROM app_household h
            JOIN household_member hm ON hm.household_id = h.id
            WHERE hm.user_id = ? AND hm.left_at IS NULL
            ORDER BY h.created_at DESC
            """, userId);

        List<HouseholdSummary> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            result.add(toSummary(row));
        }
        return result;
    }

    public HouseholdSummary findForUser(UUID householdId, UUID userId) { 
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT h.id, h.name, h.time_zone, hm.user_role
            FROM app_household h 
            JOIN household_member hm ON hm.household_id = h.id
            WHERE h.id = ? AND hm.user_id = ? AND hm.left_at IS NULL
            """, householdId, userId);

        if (rows.isEmpty()) {
            return null;
        }
        return toSummary(rows.get(0));
    }

    private HouseholdSummary toSummary(Map<String, Object> row) {
        return new HouseholdSummary(
            (UUID)row.get("id"),
            (String)row.get("name"),
            (String)row.get("time_zone"),
            (String)row.get("user_role")
        );
    }

}
