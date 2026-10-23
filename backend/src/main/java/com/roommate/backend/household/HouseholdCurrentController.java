package com.roommate.backend.household;

import com.roommate.backend.common.ApiResponse;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/households/current")
public class HouseholdCurrentController {

    private final JdbcTemplate jdbc;

    public HouseholdCurrentController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // DTOs to map the JSON requests and responses
    public record HouseholdMemberResponse(UUID userId, String name) {}
    public record CreateChoreRequest(String name, String description, LocalDateTime dueDate, UUID assigneeId) {}

    // @GetMapping("/members")
    // public ApiResponse<List<HouseholdMemberResponse>> getCurrentMembers(@AuthenticationPrincipal UUID userId) {
    //     // 1. Find the user's current household, then join with app_user to get all members
    //     List<HouseholdMemberResponse> members = jdbc.query("""
    //             SELECT u.id, u.username
    //             FROM app_user u
    //             JOIN household_member hm ON u.id = hm.user_id
    //             WHERE hm.household_id = (
    //                 SELECT household_id FROM household_member 
    //                 WHERE user_id = ? AND left_at IS NULL LIMIT 1
    //             ) AND hm.left_at IS NULL
    //             """, (rs, rowNum) -> new HouseholdMemberResponse(
    //             rs.getObject("id", UUID.class),
    //             rs.getString("username")
    //     ), userId);

    //     return ApiResponse.of(members);
    // }
    @GetMapping("/members")
    public ApiResponse<List<HouseholdMemberResponse>> getCurrentMembers(@AuthenticationPrincipal UUID userId) {
        // 1. Find the user's most recently created household, then join with app_user to get all members
        List<HouseholdMemberResponse> members = jdbc.query("""
                SELECT u.id, u.username
                FROM app_user u
                JOIN household_member hm ON u.id = hm.user_id
                WHERE hm.household_id = (
                    SELECT hm_sub.household_id 
                    FROM household_member hm_sub
                    JOIN app_household h ON hm_sub.household_id = h.id
                    WHERE hm_sub.user_id = ? AND hm_sub.left_at IS NULL 
                    ORDER BY h.created_at DESC 
                    LIMIT 1
                ) AND hm.left_at IS NULL
                """, (rs, rowNum) -> new HouseholdMemberResponse(
                rs.getObject("id", UUID.class),
                rs.getString("username")
        ), userId);

        return ApiResponse.of(members);
    }

    // @PostMapping("/chores")
    // @ResponseStatus(HttpStatus.CREATED)
    // public void createChore(@AuthenticationPrincipal UUID userId, @RequestBody CreateChoreRequest request) {
    //     // 1. Get the current user's household ID
    //     UUID householdId = jdbc.queryForObject(
    //             "SELECT household_id FROM household_member WHERE user_id = ? AND left_at IS NULL LIMIT 1",
    //             UUID.class, userId
    //     );

    //     // 2. Insert the core chore details into app_chore
    //     UUID choreId = jdbc.queryForObject("""
    //             INSERT INTO app_chore (name, description, household_id)
    //             VALUES (?, ?, ?)
    //             RETURNING id
    //             """, UUID.class, request.name(), request.description(), householdId);

    //     // 3. Insert the specific assignment and due date into app_chore_occurrence
    //     jdbc.update("""
    //             INSERT INTO app_chore_occurrence (chore_id, due_date, assignee_id)
    //             VALUES (?, ?, ?)
    //             """, choreId, request.dueDate(), request.assigneeId());
    // }

    @PostMapping("/chores")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UUID> createChore(@AuthenticationPrincipal UUID userId, @RequestBody CreateChoreRequest request) {
        // 1. Get the current user's household ID
        // UUID householdId = jdbc.queryForObject(
        //         "SELECT household_id FROM household_member WHERE user_id = ? AND left_at IS NULL LIMIT 1",
        //         UUID.class, userId
        // );
        UUID householdId = jdbc.queryForObject("""
                SELECT hm.household_id 
                FROM household_member hm
                JOIN app_household h ON hm.household_id = h.id
                WHERE hm.user_id = ? AND hm.left_at IS NULL 
                ORDER BY h.created_at DESC 
                LIMIT 1
                """, UUID.class, userId);

        // 2. Insert the core chore details into app_chore
        UUID choreId = jdbc.queryForObject("""
                INSERT INTO app_chore (name, description, household_id)
                VALUES (?, ?, ?)
                RETURNING id
                """, UUID.class, request.name(), request.description(), householdId);

        // 3. Insert the specific assignment and due date into app_chore_occurrence
        jdbc.update("""
                INSERT INTO app_chore_occurrence (chore_id, due_date, assignee_id)
                VALUES (?, ?, ?)
                """, choreId, request.dueDate(), request.assigneeId());
                
        // 4. Return the generated ID wrapped in your standard JSON response
        return ApiResponse.of(choreId);
    }

        // DTO for sending chore data to the frontend
        public record ChoreResponse(
            UUID id, 
            String name, 
            String description, 
            java.time.OffsetDateTime dueDate, 
            String assigneeName,
            java.time.OffsetDateTime completedAt
    ) {}

    @GetMapping("/chores")
    public ApiResponse<List<ChoreResponse>> getChores(@AuthenticationPrincipal UUID userId) {
        // UUID householdId = jdbc.queryForObject(
        //         "SELECT household_id FROM household_member WHERE user_id = ? AND left_at IS NULL LIMIT 1",
        //         UUID.class, userId
        // );
        UUID householdId = jdbc.queryForObject("""
                SELECT hm.household_id 
                FROM household_member hm
                JOIN app_household h ON hm.household_id = h.id
                WHERE hm.user_id = ? AND hm.left_at IS NULL 
                ORDER BY h.created_at DESC 
                LIMIT 1
                """, UUID.class, userId);

        List<ChoreResponse> chores = jdbc.query("""
                SELECT 
                    c.id, c.name, c.description, 
                    o.due_date, o.completed_at, 
                    u.username as assignee_name
                FROM app_chore c
                LEFT JOIN app_chore_occurrence o ON c.id = o.chore_id
                LEFT JOIN app_user u ON o.assignee_id = u.id
                WHERE c.household_id = ?
                ORDER BY o.due_date ASC NULLS LAST
                """, (rs, rowNum) -> new ChoreResponse(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("description"),
                rs.getObject("due_date", java.time.OffsetDateTime.class),
                rs.getString("assignee_name"),
                rs.getObject("completed_at", java.time.OffsetDateTime.class)
        ), householdId);

        return ApiResponse.of(chores);
    }

    @PutMapping("/chores/{choreId}/complete")
    public ApiResponse<String> resolveChore(@PathVariable UUID choreId) {
        jdbc.update("""
                UPDATE app_chore_occurrence 
                SET completed_at = CURRENT_TIMESTAMP 
                WHERE chore_id = ?
                """, choreId);
                
        return ApiResponse.of("Success");
    }
}