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

    @GetMapping("/members")
    public ApiResponse<List<HouseholdMemberResponse>> getCurrentMembers(@AuthenticationPrincipal UUID userId) {
        // 1. Find the user's current household, then join with app_user to get all members
        List<HouseholdMemberResponse> members = jdbc.query("""
                SELECT u.id, u.username
                FROM app_user u
                JOIN household_member hm ON u.id = hm.user_id
                WHERE hm.household_id = (
                    SELECT household_id FROM household_member 
                    WHERE user_id = ? AND left_at IS NULL LIMIT 1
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
        UUID householdId = jdbc.queryForObject(
                "SELECT household_id FROM household_member WHERE user_id = ? AND left_at IS NULL LIMIT 1",
                UUID.class, userId
        );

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
}