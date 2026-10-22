package com.roommate.backend.household;

import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/households")
public class HouseholdController {
    private final HouseholdService households;

    public HouseholdController(HouseholdService households) {
        this.households = households;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<HouseholdView> createHousehold(
            @AuthenticationPrincipal UUID userId,
            @RequestBody CreateHouseholdRequest request) {
        return ApiResponse.of(households.createHousehold(
                new ActorContext(userId), request.name(), request.timeZone()));
    }
}
