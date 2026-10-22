package com.roommate.backend.household;

import com.roommate.backend.account.User;
import com.roommate.backend.account.UserRepository;
import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiException;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HouseholdService {
    private final UserRepository users;
    private final HouseholdRepository households;

    public HouseholdService(UserRepository users, HouseholdRepository households) {
        this.users = users;
        this.households = households;
    }

    @Transactional
    public HouseholdView createHousehold(ActorContext actor, String name, String timeZone) {
        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }

        User user = users.findById(actor.userId()).orElseThrow(this::unauthenticated);
        if (user.getVerifiedAt() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EmailNotVerified",
                    "Verify your email before creating a household");
        }

        String householdName = name == null ? "" : name.strip();
        int nameLength = householdName.codePointCount(0, householdName.length());
        if (nameLength < 1 || nameLength > 80) {
            throw invalid("Household name must be 1 to 80 characters");
        }
        if (timeZone == null || !ZoneId.getAvailableZoneIds().contains(timeZone)) {
            throw invalid("Time zone must be a valid IANA zone");
        }

        HouseholdView household = households.create(householdName, timeZone);
        households.addOwner(household.id(), user.getId());
        return household;
    }

    private ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated", "Not logged in");
    }

    private ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ValidationError", message);
    }
}
