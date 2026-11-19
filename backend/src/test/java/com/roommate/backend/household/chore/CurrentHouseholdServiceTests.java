package com.roommate.backend.household.chore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.roommate.backend.common.ApiException;
import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import com.roommate.backend.household.recurrence.RotationService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class CurrentHouseholdServiceTests {
    @Mock
    private CurrentHouseholdRepository repository;

    @Mock
    private RotationService rotation;

    @Mock
    private ChoreNotifications notifications;

    @Mock
    private ChoreRequests requests;

    private CurrentHouseholdService service;

    @BeforeEach
    void setUp() {
        var clock = Clock.fixed(Instant.parse("2026-11-20T00:00:00Z"), ZoneOffset.UTC);
        service = new CurrentHouseholdService(repository, rotation, notifications, requests, clock);
    }

    @Test
    void ch1CreatesAChoreAndUsesItsIdForTheOccurrence() {
        UUID userId = UUID.randomUUID();
        UUID householdId = UUID.randomUUID();
        UUID choreId = UUID.randomUUID();
        UUID occurrenceId = UUID.randomUUID();
        UUID assignee = UUID.randomUUID();
        LocalDateTime due = LocalDateTime.of(2026, 11, 21, 12, 0);
        Instant dueInstant = due.toInstant(ZoneOffset.UTC);
        CreateChoreRequest request = new CreateChoreRequest("Take out trash", "Use the blue bin", due, assignee);

        when(repository.findCurrentHouseholdId(userId)).thenReturn(Optional.of(householdId));
        when(repository.lockHousehold(householdId)).thenReturn(Optional.of(ZoneOffset.UTC));
        when(repository.findScope(householdId, userId)).thenReturn(Optional.of(new ChoreScope(householdId, ZoneOffset.UTC, "owner")));
        when(repository.isActiveMember(householdId, assignee)).thenReturn(true);
        when(repository.insertChore(householdId, userId, request.name(), request.description())).thenReturn(choreId);
        when(repository.insertOccurrence(choreId, dueInstant, assignee, null)).thenReturn(Optional.of(occurrenceId));
        when(requests.once(eq(householdId), eq(userId), eq("create"), isNull(), eq(request), eq(UUID.class), any(), any()))
                .thenAnswer(invocation -> invocation.<Supplier<UUID>>getArgument(7).get());

        assertEquals(choreId, service.createChore(userId, request));

        var order = inOrder(repository, notifications);
        order.verify(repository).insertChore(householdId, userId, request.name(), request.description());
        order.verify(repository).insertOccurrence(choreId, dueInstant, assignee, null);
        order.verify(notifications).queueAssignment(occurrenceId, assignee, 0);
    }

    @Test
    void doesNotWriteAChoreWhenTheUserHasNoCurrentHousehold() {
        UUID userId = UUID.randomUUID();
        when(repository.findCurrentHouseholdId(userId)).thenReturn(Optional.empty());
        CreateChoreRequest request = new CreateChoreRequest("Take out trash", null, null, null);

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> service.createChore(userId, request)).getStatus());

        verify(repository).findCurrentHouseholdId(userId);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void ch6ListsChoresForTheHouseholdResolvedFromTheUser() {
        UUID userId = UUID.randomUUID();
        UUID householdId = UUID.randomUUID();
        when(repository.findCurrentHouseholdId(userId)).thenReturn(Optional.of(householdId));
        when(repository.findScope(householdId, userId)).thenReturn(Optional.of(new ChoreScope(householdId, ZoneOffset.UTC, "member")));
        var occurrence = new CurrentHouseholdRepository.Occurrence(UUID.randomUUID(), UUID.randomUUID(),
                null, "Vacuum", null, null, null, null, null, null, 0, 0, RecurrenceFrequency.NONE, false, false);
        when(repository.findChores(householdId, null)).thenReturn(List.of(occurrence));

        assertEquals(List.of(occurrence.view(Instant.parse("2026-11-20T00:00:00Z"))), service.getChores(userId));
    }
}
