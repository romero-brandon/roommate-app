package com.roommate.backend.household.current;

import com.roommate.backend.common.ApiResponse;
import com.roommate.backend.household.chore.ChoreResponse;
import com.roommate.backend.household.chore.CreateChoreRequest;
import com.roommate.backend.household.chore.CurrentHouseholdService.AssignRequest;
import com.roommate.backend.household.chore.CurrentHouseholdService.ChoreOptions;
import com.roommate.backend.household.chore.CurrentHouseholdService.EditRequest;
import com.roommate.backend.household.chore.CurrentHouseholdService.HistoryItem;
import com.roommate.backend.household.chore.CurrentHouseholdService.ResumeRequest;
import com.roommate.backend.household.chore.CurrentHouseholdService.RotationRequest;
import com.roommate.backend.household.chore.CurrentHouseholdService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/households")
public class CurrentHouseholdController {
    private final CurrentHouseholdService chores;

    public CurrentHouseholdController(CurrentHouseholdService chores) {
        this.chores = chores;
    }

    @GetMapping("/current/members")
    public ApiResponse<List<HouseholdMemberResponse>> getCurrentMembers(@AuthenticationPrincipal UUID userId) {
        return ApiResponse.of(chores.getMembers(userId));
    }

    @GetMapping("/{scope}/chores/options")
    public ApiResponse<ChoreOptions> options(@AuthenticationPrincipal UUID userId, @PathVariable String scope) {
        return ApiResponse.of(chores.getOptions(userId, scope));
    }

    @PostMapping("/{scope}/chores")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UUID> createChore(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                                        @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
                                        @RequestBody CreateChoreRequest request) {
        return ApiResponse.of(chores.createChore(userId, scope, request, requestKey));
    }

    @GetMapping("/{scope}/chores")
    public ApiResponse<List<ChoreResponse>> getChores(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                                                      @RequestParam(defaultValue = "false") boolean mine) {
        return ApiResponse.of(chores.getChores(userId, scope, mine));
    }

    @PatchMapping("/{scope}/occurrences/{id}")
    public ApiResponse<ChoreResponse> edit(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                                           @PathVariable UUID id, @RequestBody EditRequest request) {
        return ApiResponse.of(chores.edit(userId, scope, id, request));
    }

    @PostMapping("/{scope}/occurrences/{id}/assignment")
    public ApiResponse<ChoreResponse> assign(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                                             @PathVariable UUID id, @RequestBody AssignRequest request) {
        return ApiResponse.of(chores.assign(userId, scope, id, request));
    }

    @PostMapping("/{scope}/occurrences/{id}/complete")
    public ApiResponse<ChoreResponse> complete(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
            @PathVariable UUID id, @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @RequestBody VersionRequest request) {
        return ApiResponse.of(chores.complete(userId, scope, id, request.version(), requestKey));
    }

    @PutMapping("/current/chores/{choreId}/complete")
    public ApiResponse<String> resolveChore(@AuthenticationPrincipal UUID userId, @PathVariable UUID choreId) {
        chores.completeLegacy(userId, choreId);
        return ApiResponse.of("Success");
    }

    @PostMapping("/{scope}/occurrences/{id}/undo")
    public ApiResponse<ChoreResponse> undo(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
            @PathVariable UUID id, @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @RequestBody VersionRequest request) {
        return ApiResponse.of(chores.undo(userId, scope, id, request.version(), requestKey));
    }

    @PostMapping("/{scope}/occurrences/{id}/cancel")
    public ApiResponse<ChoreResponse> cancel(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                                             @PathVariable UUID id, @RequestBody VersionRequest request) {
        return ApiResponse.of(chores.cancel(userId, scope, id, request.version()));
    }

    @PostMapping("/{scope}/chores/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelSeries(@AuthenticationPrincipal UUID userId, @PathVariable String scope, @PathVariable UUID id) {
        chores.cancelSeries(userId, scope, id);
    }

    @PutMapping("/{scope}/chores/{id}/rotation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void configureRotation(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                                  @PathVariable UUID id, @RequestBody RotationRequest request) {
        chores.configureRotation(userId, scope, id, request);
    }

    @PostMapping("/{scope}/chores/{id}/rotation/resume")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resumeRotation(@AuthenticationPrincipal UUID userId, @PathVariable String scope,
                               @PathVariable UUID id, @RequestBody ResumeRequest request) {
        chores.resumeRotation(userId, scope, id, request);
    }

    @GetMapping("/{scope}/history")
    public ApiResponse<List<HistoryItem>> history(@AuthenticationPrincipal UUID userId, @PathVariable String scope) {
        return ApiResponse.of(chores.history(userId, scope));
    }

    public record VersionRequest(Integer version) {}
}
