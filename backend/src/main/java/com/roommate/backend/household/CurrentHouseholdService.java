package com.roommate.backend.household;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CurrentHouseholdService {
    private final CurrentHouseholdRepository households;

    public CurrentHouseholdService(CurrentHouseholdRepository households) {
        this.households = households;
    }

    public List<HouseholdMemberResponse> getMembers(UUID userId) {
        return households.findCurrentMembers(userId);
    }

    @Transactional
    public UUID createChore(UUID userId, CreateChoreRequest request) {
        UUID householdId = households.getCurrentHouseholdId(userId);
        UUID choreId = households.insertChore(householdId, request.name(), request.description());
        households.insertChoreOccurrence(choreId, request.dueDate(), request.assigneeId());
        return choreId;
    }

    public List<ChoreResponse> getChores(UUID userId) {
        UUID householdId = households.getCurrentHouseholdId(userId);
        return households.findChores(householdId);
    }

    public void completeChore(UUID choreId) {
        households.markChoreOccurrencesComplete(choreId);
    }
}
