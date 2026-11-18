package com.roommate.backend.household;

import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/v1/households")
public class HouseholdController {
    private final HouseholdService households;

    public HouseholdController(HouseholdService households) {
        this.households = households;
    }

    @GetMapping
    public ApiResponse<List<HouseholdSummary>> listHouseholds(
            @AuthenticationPrincipal UUID userId) {
        return ApiResponse.of(households.listHouseholds(new ActorContext(userId)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<HouseholdView> createHousehold(
            @AuthenticationPrincipal UUID userId,
            @RequestBody CreateHouseholdRequest request) {
        return ApiResponse.of(households.createHousehold(
                new ActorContext(userId), request.name(), request.timeZone()));
    }
    
    @GetMapping("/{householdId}")
    public ApiResponse<HouseholdSummary> getHousehold(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID householdId) {
        return ApiResponse.of(households.getHousehold(new ActorContext(userId), householdId));
    }

    @GetMapping("/{householdId}/members")
    public ApiResponse<HouseholdService.MemberPage> listMembers(@AuthenticationPrincipal UUID userId,
            @PathVariable UUID householdId, @RequestParam(required = false) UUID cursor) {
        return ApiResponse.of(households.listMembers(new ActorContext(userId), householdId, cursor));
    }

    public record RoleChange(String role, Integer expectedVersion) {}

    @PatchMapping("/{householdId}/members/{memberId}")
    public ApiResponse<MembershipView> setRole(@AuthenticationPrincipal UUID userId, @PathVariable UUID householdId,
            @PathVariable UUID memberId, @RequestBody RoleChange change) {
        return ApiResponse.of(households.setRole(new ActorContext(userId), householdId, memberId,
                change.role(), change.expectedVersion()));
    }

    @PostMapping("/{householdId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InvitationView> createInvitation(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID householdId) {
        return ApiResponse.of(households.createInvitation(
                new ActorContext(userId), householdId));
    }

    @DeleteMapping("/{householdId}/invitations/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeInvitation(
            @AuthenticationPrincipal UUID userId,
            @PathVariable UUID householdId,
            @PathVariable UUID invitationId) {
        households.revokeInvitation(new ActorContext(userId), householdId, invitationId);
    }

    @PostMapping("/join")
    public ApiResponse<HouseholdSummary> joinHousehold(
            @AuthenticationPrincipal UUID userId,
            @RequestBody JoinHouseholdRequest request) {
        return ApiResponse.of(households.joinHousehold(
                new ActorContext(userId), request.code()));
    }
}
