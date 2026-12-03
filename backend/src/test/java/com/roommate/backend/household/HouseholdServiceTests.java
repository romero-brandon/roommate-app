package com.roommate.backend.household;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;

import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiException;
import com.roommate.backend.household.chore.CreateChoreRequest;
import com.roommate.backend.household.chore.CurrentHouseholdRepository;
import com.roommate.backend.household.chore.CurrentHouseholdService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class HouseholdServiceTests {
    @Autowired
    private HouseholdService service;

    @Autowired
    private CurrentHouseholdService currentHousehold;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoSpyBean
    private HouseholdRepository households;

    @MockitoSpyBean
    private CurrentHouseholdRepository choreRepository;

    @Test
    void hh1CreatesHouseholdAndActiveOwner() {
        UUID userId = createUser(true);

        HouseholdView household = service.createHousehold(
                new ActorContext(userId), "  Our apartment  ", "America/New_York");

        assertNotNull(household.id());
        assertNotNull(household.createdAt());
        assertEquals("Our apartment", household.name());
        assertEquals("America/New_York", household.timeZone());
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM app_household
                WHERE id = ? AND name = ? AND time_zone = ?
                """, Integer.class, household.id(), household.name(), household.timeZone()));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM household_member
                WHERE user_id = ? AND household_id = ? AND user_role = 'owner'
                    AND left_at IS NULL AND joined_at IS NOT NULL
                """, Integer.class, userId, household.id()));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 80})
    void hh2AcceptsNameLengthBoundaries(int length) {
        HouseholdView household = service.createHousehold(
                new ActorContext(createUser(true)), "x".repeat(length), "Etc/UTC");

        assertEquals(length, household.name().length());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void hh2RejectsMissingOrBlankNames(String name) {
        ApiException error = assertThrows(ApiException.class, () -> service.createHousehold(
                new ActorContext(createUser(true)), name, "Etc/UTC"));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, error.getStatus());
    }

    @Test
    void hh2RejectsNamesLongerThan80Characters() {
        ApiException error = assertThrows(ApiException.class, () -> service.createHousehold(
                new ActorContext(createUser(true)), "x".repeat(81), "Etc/UTC"));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, error.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"America/New_York", "Europe/London", "Asia/Kathmandu", "UTC"})
    void hh3AcceptsIanaZones(String timeZone) {
        HouseholdView household = service.createHousehold(
                new ActorContext(createUser(true)), "Home", timeZone);

        assertEquals(timeZone, household.timeZone());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Invalid/Zone", "+05:00", "GMT+02:00", " America/New_York "})
    void hh3RejectsInvalidZonesAndOffsetOnlyZones(String timeZone) {
        ApiException error = assertThrows(ApiException.class, () -> service.createHousehold(
                new ActorContext(createUser(true)), "Home", timeZone));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, error.getStatus());
    }

    @Test
    void hh4RejectsUnverifiedUsers() {
        UUID userId = createUser(false);
        ApiException error = assertThrows(ApiException.class, () -> service.createHousehold(
                new ActorContext(userId), "Home", "Etc/UTC"));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        assertEquals("EmailNotVerified", error.getCode());
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM household_member WHERE user_id = ?", Integer.class, userId));
    }

    @Test
    void createInvitationRejectsAnUnknownUser() {
        UUID householdId = UUID.randomUUID();
        ActorContext unknownUser = new ActorContext(UUID.randomUUID());
        ApiException error = assertThrows(ApiException.class,
                () -> service.createInvitation(unknownUser, householdId));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        assertEquals("Unauthenticated", error.getCode());
    }

    @Test
    void joinHouseholdRequiresAnAuthenticatedActor() {
        for (ActorContext actor : new ActorContext[] {null, new ActorContext(null)}) {
            ApiException error = assertThrows(ApiException.class,
                    () -> service.joinHousehold(actor, "example-code"));
            assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
            assertEquals("Unauthenticated", error.getCode());
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void joinHouseholdRequiresANonblankInviteCode(String code) {
        ActorContext actor = new ActorContext(createUser(true));
        ApiException error = assertThrows(ApiException.class, () -> service.joinHousehold(actor, code));
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, error.getStatus());
        assertEquals("ValidationError", error.getCode());
        assertEquals("Invite code is required", error.getMessage());
    }

    @Test
    void hh5RejectsMissingOrUnknownActors() {
        for (ActorContext actor : new ActorContext[] {
                null, new ActorContext(null), new ActorContext(UUID.randomUUID())}) {
            ApiException error = assertThrows(ApiException.class,
                    () -> service.createHousehold(actor, "Home", "Etc/UTC"));
            assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void hh6RollsBackHouseholdWhenOwnerMembershipFails() {
        UUID userId = createUser(true);
        String name = "Rollback " + UUID.randomUUID();
        doAnswer(invocation -> {
            UUID householdId = invocation.getArgument(0);
            assertEquals(1, jdbc.queryForObject(
                    "SELECT count(*) FROM app_household WHERE id = ?", Integer.class, householdId));
            throw new DataIntegrityViolationException("Simulated membership failure");
        }).when(households).addOwner(any(), any());

        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> service.createHousehold(new ActorContext(userId), name, "Etc/UTC"));

            assertEquals(0, jdbc.queryForObject(
                    "SELECT count(*) FROM app_household WHERE name = ?", Integer.class, name));
        } finally {
            jdbc.update("DELETE FROM app_household WHERE name = ?", name);
            jdbc.update("DELETE FROM app_user WHERE id = ?", userId);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackChoreWhenItsOccurrenceCannotBeSaved() {
        UUID userId = createUser(true);
        HouseholdView household = service.createHousehold(new ActorContext(userId), "Test home", "Etc/UTC");

        try {
            doAnswer(invocation -> {
                UUID choreId = invocation.getArgument(0);
                assertEquals(1, jdbc.queryForObject(
                        "SELECT count(*) FROM app_chore WHERE id = ?", Integer.class, choreId));
                throw new DataIntegrityViolationException("Simulated occurrence failure");
            }).when(choreRepository).insertOccurrence(any(), isNull(), isNull(), isNull());
            CreateChoreRequest request = new CreateChoreRequest("Take out trash", null, null, null);
            assertThrows(DataIntegrityViolationException.class, () -> currentHousehold.createChore(userId, request));

            assertEquals(0, jdbc.queryForObject(
                    "SELECT count(*) FROM app_chore WHERE household_id = ?", Integer.class, household.id()));
        } finally {
            jdbc.update("DELETE FROM app_household WHERE id = ?", household.id());
            jdbc.update("DELETE FROM app_user WHERE id = ?", userId);
        }
    }

    private UUID createUser(boolean verified) {
        String suffix = UUID.randomUUID().toString();
        return jdbc.queryForObject("""
                INSERT INTO app_user (username, email, password_hash, verified_at)
                VALUES (?, ?, 'test-hash', CASE WHEN ? THEN now() ELSE NULL END)
                RETURNING id
                """, UUID.class, "test-" + suffix, suffix + "@example.test", verified);
    }
}
