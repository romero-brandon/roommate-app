package com.roommate.backend.household;

import com.roommate.backend.common.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/households/current")
public class CurrentHouseholdController {
    private final CurrentHouseholdService currentHousehold;

    public CurrentHouseholdController(CurrentHouseholdService currentHousehold) {
        this.currentHousehold = currentHousehold;
    }

    @GetMapping("/members")
    public ApiResponse<List<HouseholdMemberResponse>> getCurrentMembers(@AuthenticationPrincipal UUID userId) {
        return ApiResponse.of(currentHousehold.getMembers(userId));
    }

    @PostMapping("/chores")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UUID> createChore(
            @AuthenticationPrincipal UUID userId, @RequestBody CreateChoreRequest request) {
        return ApiResponse.of(currentHousehold.createChore(userId, request));
    }

    @GetMapping("/chores")
    public ApiResponse<List<ChoreResponse>> getChores(@AuthenticationPrincipal UUID userId) {
        return ApiResponse.of(currentHousehold.getChores(userId));
    }

    @PutMapping("/chores/{choreId}/complete")
    public ApiResponse<String> resolveChore(@PathVariable UUID choreId) {
        currentHousehold.completeChore(choreId);
        return ApiResponse.of("Success");
    }
}
