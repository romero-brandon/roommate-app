package com.roommate.backend.household;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import org.springframework.jdbc.core.RowMapper;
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

    private static final String MEMBERS = """
            SELECT m.id, u.username, m.user_role, m.joined_at, m.version
            FROM household_member m JOIN app_user u ON u.id = m.user_id
            WHERE m.household_id = ? AND m.left_at IS NULL
            """;
    private static final RowMapper<MembershipView> MEMBER_VIEW = (row, index) -> new MembershipView(
            row.getObject("id", UUID.class), row.getString("username"), row.getString("user_role"),
            row.getTimestamp("joined_at").toInstant(), row.getInt("version"));

    public List<MembershipView> listMembers(UUID householdId, UUID cursor, int limit) {
        if (cursor == null) {
            return jdbc.query(MEMBERS + " ORDER BY m.id LIMIT ?", MEMBER_VIEW, householdId, limit);
        }
        return jdbc.query(MEMBERS + " AND m.id > ? ORDER BY m.id LIMIT ?", MEMBER_VIEW, householdId, cursor, limit);
    }

    public void lockHousehold(UUID householdId) {
        jdbc.queryForList("SELECT id FROM app_household WHERE id = ? FOR UPDATE", UUID.class, householdId);
    }

    public MembershipView lockMember(UUID householdId, UUID memberId) {
        return jdbc.query(MEMBERS + " AND m.id = ? FOR UPDATE OF m", MEMBER_VIEW, householdId, memberId)
                .stream().findFirst().orElse(null);
    }

    public MembershipView updateRole(UUID householdId, UUID memberId, String role) {
        return jdbc.queryForObject("""
                UPDATE household_member m
                SET user_role = ?, version = version + 1,
                    promoted_at = CASE WHEN ? = 'admin' THEN clock_timestamp() ELSE NULL END
                FROM app_user u
                WHERE m.household_id = ? AND m.id = ? AND m.left_at IS NULL AND u.id = m.user_id
                RETURNING m.id, u.username, m.user_role, m.joined_at, m.version
                """, MEMBER_VIEW, role, role, householdId, memberId);
    }

    // Role in the household, null if not a current member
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

    // True even if they left before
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
            SET left_at = NULL, user_role = 'member', joined_at = now(), promoted_at = NULL, version = version + 1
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
    
    // Null if no invite matches, revoked/expired are worked out in the SQL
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

    // Returns 0 if it's missing, from another household, or already revoked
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
