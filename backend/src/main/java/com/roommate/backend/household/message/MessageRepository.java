package com.roommate.backend.household.message;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {
    // The SQL query to select messages for a household, including the author's username and whether the message is pinned.
    private static final String SELECT_MESSAGE = """
            SELECT m.id, u.username, m.body, m.created_at, m.pinned_at IS NOT NULL AS pinned,
                   m.away_start, m.away_end
            FROM app_message m JOIN app_user u ON u.id = m.author_id
            WHERE m.household_id = ?
            """;

    //SQL query to order messages by pinned status, creation time, and ID, with a limit on the number of results returned.
    private static final String BOARD_ORDER =
            " ORDER BY (m.pinned_at IS NOT NULL) DESC, m.created_at DESC, m.id DESC LIMIT ?";

    private static final RowMapper<MessageView> VIEW = (row, index) -> new MessageView(
            row.getObject("id", UUID.class), row.getString("username"), row.getString("body"),
            row.getTimestamp("created_at").toInstant(), row.getBoolean("pinned"),
            row.getObject("away_start", LocalDate.class), row.getObject("away_end", LocalDate.class));

    private final JdbcTemplate jdbc;

    public MessageRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    MessageView insert(UUID household, UUID author, String body, LocalDate start, LocalDate end) {
        UUID id = jdbc.queryForObject("""
                INSERT INTO app_message (household_id, author_id, body, away_start, away_end)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """, UUID.class, household, author, body, start, end);
        // Read the post back with the author's name and the timestamp assigned by the database.
        return find(household, id);
    }

    MessageView find(UUID household, UUID id) {
        return jdbc.query(SELECT_MESSAGE + " AND m.id = ?", VIEW, household, id)
                .stream().findFirst().orElse(null);
    }

    List<MessageView> listPage(UUID household, MessageService.Cursor after, int limit) {
        if (after == null) {
            return jdbc.query(SELECT_MESSAGE + BOARD_ORDER, VIEW, household, limit);
        }
        //The ID breaks ties when two posts have the same timestamp.
        return jdbc.query(SELECT_MESSAGE + """
                 AND ((m.pinned_at IS NOT NULL), m.created_at, m.id) < (?, ?, ?)
                """ + BOARD_ORDER, VIEW, household, after.pinned(),
                after.createdAt().atOffset(ZoneOffset.UTC), after.id(), limit);
    }

    int countPinned(UUID household) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM app_message WHERE household_id = ? AND pinned_at IS NOT NULL
                """, Integer.class, household);
    }

    void setPinned(UUID household, UUID id, boolean pinned) {
        jdbc.update("""
                UPDATE app_message SET pinned_at = CASE WHEN ? THEN now() ELSE NULL END
                WHERE household_id = ? AND id = ?
                """, pinned, household, id);
    }
}
