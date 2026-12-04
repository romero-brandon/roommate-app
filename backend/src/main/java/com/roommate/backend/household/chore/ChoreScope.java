package com.roommate.backend.household.chore;

import com.roommate.backend.common.ApiException;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.http.HttpStatus;

record ChoreScope(UUID householdId, ZoneId zone, String role) {
    // both spellings of the administrator role have the same permissions here
    boolean canManage() {
        return "owner".equalsIgnoreCase(role)
                || "administrator".equalsIgnoreCase(role)
                || "admin".equalsIgnoreCase(role);
    }

    void requireManager() {
        if (!canManage()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "Only an owner or administrator can manage chores");
        }
    }
}
