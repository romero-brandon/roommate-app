package com.roommate.backend.household;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.Duration;
import java.time.Instant;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import org.springframework.test.web.servlet.ResultActions;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class HouseholdControllerTests {
    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder encoder;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void hh1CreatesHouseholdAndOwnerUsingTheLoginSession() throws Exception {
        LoggedInUser user = login(true);
        String name = "Our home " + UUID.randomUUID();

        var response = mvc.perform(post("/api/v1/households")
                        .session(user.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"  %s  ","timeZone":"America/New_York"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value(name))
                .andExpect(jsonPath("$.data.timeZone").value("America/New_York"))
                .andExpect(jsonPath("$.data.createdAt").isString())
                .andExpect(jsonPath("$.requestId").isString());

        UUID householdId = jdbc.queryForObject(
                "SELECT id FROM app_household WHERE name = ?", UUID.class, name);
        response.andExpect(jsonPath("$.data.id").value(householdId.toString()));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM household_member
                WHERE user_id = ? AND household_id = ? AND user_role = 'owner' AND left_at IS NULL
                """, Integer.class, user.id(), householdId));
    }

    @Test
    void hh5RejectsRequestsWithoutALoginSession() throws Exception {
        mvc.perform(post("/api/v1/households")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Home","timeZone":"Etc/UTC"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("Unauthenticated"));
    }

    @Test
    void listsAllActiveHouseholdsWithTheUsersRoleAndExcludesOtherMemberships() throws Exception {
        LoggedInUser user = login(true);
        UUID owned = addHouseholdMembership(user.id(), "2025-01-01T00:00:00Z", false);
        UUID administered = addHouseholdMembership(user.id(), "2025-02-01T00:00:00Z", false);
        UUID joined = addHouseholdMembership(user.id(), "2025-03-01T00:00:00Z", false);
        addHouseholdMembership(user.id(), "2025-04-01T00:00:00Z", true);
        addHouseholdMembership(login(true).id(), "2025-05-01T00:00:00Z", false);
        jdbc.update("UPDATE household_member SET user_role = 'owner' WHERE household_id = ?", owned);
        jdbc.update("UPDATE household_member SET user_role = 'admin' WHERE household_id = ?", administered);
        jdbc.update("UPDATE app_household SET name = 'Owned home' WHERE id = ?", owned);
        jdbc.update("UPDATE app_household SET name = 'Administered home' WHERE id = ?", administered);
        jdbc.update("UPDATE app_household SET name = 'Joined home' WHERE id = ?", joined);

        mvc.perform(get("/api/v1/households").session(user.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].id").value(joined.toString()))
                .andExpect(jsonPath("$.data[0].name").value("Joined home"))
                .andExpect(jsonPath("$.data[0].timeZone").value("Etc/UTC"))
                .andExpect(jsonPath("$.data[0].role").value("member"))
                .andExpect(jsonPath("$.data[1].id").value(administered.toString()))
                .andExpect(jsonPath("$.data[1].name").value("Administered home"))
                .andExpect(jsonPath("$.data[1].role").value("admin"))
                .andExpect(jsonPath("$.data[2].id").value(owned.toString()))
                .andExpect(jsonPath("$.data[2].name").value("Owned home"))
                .andExpect(jsonPath("$.data[2].role").value("owner"))
                .andExpect(jsonPath("$.requestId").isString());
    }

    @Test
    void returnsAnEmptyListForAUserWithoutHouseholds() throws Exception {
        mvc.perform(get("/api/v1/households").session(login(false).session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void sec1RequiresLoginToListHouseholds() throws Exception {
        mvc.perform(get("/api/v1/households"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("Unauthenticated"));
    }

    @Test
    void hh10Ch6Co1ListsMembersAndManagesChoresInTheMostRecentlyCreatedActiveHousehold() throws Exception {
        LoggedInUser user = login(true);
        UUID olderHousehold = addHouseholdMembership(user.id(), "2025-01-01T00:00:00Z", false);
        UUID currentHousehold = addHouseholdMembership(user.id(), "2025-02-01T00:00:00Z", false);
        jdbc.update("UPDATE household_member SET user_role = 'owner' WHERE household_id = ? AND user_id = ?",
                currentHousehold, user.id());
        addHouseholdMembership(user.id(), "2025-03-01T00:00:00Z", true);
        jdbc.update("INSERT INTO app_chore (name, household_id) VALUES ('Older chore', ?)", olderHousehold);

        mvc.perform(get("/api/v1/households/current/members").session(user.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].userId").value(user.id().toString()));

        var created = mvc.perform(post("/api/v1/households/current/chores")
                        .session(user.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Take out trash","description":"Use the blue bin",
                                 "dueDate":"%s","assigneeId":"%s"}
                                """.formatted(LocalDate.now(ZoneOffset.UTC).plusDays(1).atTime(12, 0), user.id())))
                .andExpect(status().isCreated());
        UUID choreId = jdbc.queryForObject("""
                SELECT id FROM app_chore WHERE household_id = ? AND name = 'Take out trash'
                """, UUID.class, currentHousehold);
        created.andExpect(jsonPath("$.data").value(choreId.toString()));

        mvc.perform(get("/api/v1/households/current/chores").session(user.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(choreId.toString()))
                .andExpect(jsonPath("$.data[0].dueDate").isString())
                .andExpect(jsonPath("$.data[0].assigneeName").isString())
                .andExpect(jsonPath("$.data[0].completedAt").doesNotExist());

        mvc.perform(put("/api/v1/households/current/chores/{choreId}/complete", choreId)
                        .session(user.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("Success"));

        mvc.perform(get("/api/v1/households/current/chores").session(user.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].completedAt").isString());
    }

    @Test
    void hh4RejectsUsersWhoseEmailIsNotVerified() throws Exception {
        LoggedInUser user = login(false);

        mvc.perform(post("/api/v1/households")
                        .session(user.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Home","timeZone":"Etc/UTC"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("EmailNotVerified"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"\",\"timeZone\":\"Etc/UTC\"}",
            "{\"name\":\"Home\",\"timeZone\":\"+05:00\"}",
            "{\"name\":\"Home\"}",
            "{\"timeZone\":\"Etc/UTC\"}"
    })
    void hh2Hh3ReturnsValidationErrorsForInvalidInput(String body) throws Exception {
        mvc.perform(post("/api/v1/households")
                        .session(login(true).session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("ValidationError"))
                .andExpect(jsonPath("$.error.message").isString());
    }

    @Test
    void hh7OwnerCanGenerateASevenDayInvite() throws Exception {
        LoggedInUser owner = login(true);
        UUID household = ownedHousehold(owner);
        Instant issued = Instant.parse("2026-11-20T15:00:00Z");
        Instant expires = issued.plus(Duration.ofDays(7));
        try (var time = mockStatic(Instant.class, CALLS_REAL_METHODS)) {
            time.when(Instant::now).thenReturn(issued);
            var invite = createInvite(owner, household);
            assertEquals(expires, Instant.parse(invite.read("$.data.expiresAt", String.class)));
        }
        assertEquals(expires, jdbc.queryForObject(
                "SELECT expires_at FROM app_invitation WHERE household_id = ? AND created_by = ?",
                java.sql.Timestamp.class, household, owner.id()).toInstant());
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin", "member"})
    void hh7NonOwnersCannotGenerateInvites(String role) throws Exception {
        UUID household = ownedHousehold(login(true));
        LoggedInUser caller = login(true);
        addMember(household, caller, role);
        mvc.perform(post("/api/v1/households/{id}/invitations", household).session(caller.session()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("NotOwner"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM app_invitation WHERE household_id = ?",
                Integer.class, household));
    }

    @Test
    void hh8JoiningWithOwnersCodeAddsMemberToSettingsRoster() throws Exception {
        LoggedInUser owner = login(true);
        UUID household = ownedHousehold(owner);
        LoggedInUser joining = login(true);
        String code = createInvite(owner, household).read("$.data.code");
        join(joining, code).andExpect(status().isOk());
        assertEquals("member", activeRole(household, joining));
        mvc.perform(get(ROSTER, household).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].username", containsInAnyOrder(owner.username(), joining.username())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "expired", "revoked"})
    void hh9RejectsUnusableCodesWithoutAddingMembership(String kind) throws Exception {
        LoggedInUser owner = login(true);
        UUID household = ownedHousehold(owner);
        LoggedInUser joining = login(true);
        String code = UUID.randomUUID().toString();
        if (!kind.equals("unknown")) {
            var invite = createInvite(owner, household);
            code = invite.read("$.data.code");
            UUID id = UUID.fromString(invite.read("$.data.id", String.class));
            if (kind.equals("revoked")) {
                mvc.perform(delete("/api/v1/households/{household}/invitations/{invite}", household, id)
                                .session(owner.session()))
                        .andExpect(status().isNoContent());
                assertEquals(true, jdbc.queryForObject(
                        "SELECT revoked_at IS NOT NULL FROM app_invitation WHERE id = ?", Boolean.class, id));
            } else {
                jdbc.update("UPDATE app_invitation SET expires_at = now() - interval '1 second' WHERE id = ?", id);
            }
        }
        boolean unknown = kind.equals("unknown");
        join(joining, code).andExpect(unknown ? status().isNotFound() : status().isGone())
                .andExpect(jsonPath("$.error.code").value(unknown ? "InvitationNotFound" : "InvitationExpired"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM household_member WHERE household_id = ? AND user_id = ?",
                Integer.class, household, joining.id()));
    }

    @Test
    void hh10RosterContainsExactlyTheFourActiveUsernamesInTheSelectedHousehold() throws Exception {
        LoggedInUser owner = login(true);
        UUID household = ownedHousehold(owner);
        LoggedInUser admin = login(true);
        LoggedInUser member = login(true);
        LoggedInUser roommate = login(true);
        addMember(household, admin, "admin");
        addMember(household, member, "member");
        addMember(household, roommate, "member");
        LoggedInUser departed = login(true);
        addMember(household, departed, "member");
        jdbc.update("UPDATE household_member SET left_at = now() WHERE household_id = ? AND user_id = ?",
                household, departed.id());
        UUID otherHousehold = ownedHousehold(login(true));
        addMember(otherHousehold, member, "admin");

        mvc.perform(get(ROSTER, household).session(member.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].role", containsInAnyOrder("owner", "admin", "member", "member")))
                .andExpect(jsonPath("$.data.items[*].username", containsInAnyOrder(
                        owner.username(), admin.username(), member.username(), roommate.username())));
    }

    @Test
    void sec1Sec2SettingsRosterRequiresLoginAndHouseholdMembership() throws Exception {
        UUID household = ownedHousehold(login(true));
        mvc.perform(get(ROSTER, household))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("Unauthenticated"));
        mvc.perform(get(ROSTER, household).session(login(true).session()))
                .andExpect(status().isNotFound());
    }

    // hh11: Only owners may promote or demote other members, and only the selected membership is affected. 
    private static final String CHANGE_ROLE = "/api/v1/households/{household}/members/{member}";

    @Test
    void hh11OwnerPromotesThenDemotesOnlyTheSelectedMembership() throws Exception {
        LoggedInUser owner = login(true);
        UUID household = ownedHousehold(owner);
        UUID otherHousehold = ownedHousehold(login(true));
        LoggedInUser target = login(true);
        addMember(household, target, "member");
        addMember(otherHousehold, target, "member");

        int version = 0;
        UUID membership = membershipId(household, target);
        for (String role : new String[] {"admin", "member"}) {
            changeRole(owner, household, membership, role, version).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.version").value(++version))
                    .andExpect(jsonPath("$.data.role").value(role));
            assertEquals(role.equals("admin"), jdbc.queryForObject(
                    "SELECT promoted_at IS NOT NULL FROM household_member WHERE id = ?", Boolean.class, membership));
            assertEquals(role, activeRole(household, target));
            assertEquals("member", activeRole(otherHousehold, target));
            assertEquals("owner", activeRole(household, owner));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin", "member"})
    void hh11OnlyOwnersMayPromoteOrDemote(String callerRole) throws Exception {
        UUID household = ownedHousehold(login(true));
        LoggedInUser caller = login(true);
        addMember(household, caller, callerRole);
        for (String initial : new String[] {"member", "admin"}) {
            LoggedInUser target = login(true);
            addMember(household, target, initial);
            changeRole(caller, household, membershipId(household, target), initial.equals("member") ? "admin" : "member", 0)
                    .andExpect(status().isForbidden());
            assertEquals(initial, activeRole(household, target));
        }
    }

    @Test
    void hh11RejectsStaleInvalidAndOutOfScopeRoleChanges() throws Exception {
        LoggedInUser owner = login(true);
        UUID household = ownedHousehold(owner);
        LoggedInUser target = login(true);
        addMember(household, target, "member");
        UUID membership = membershipId(household, target);
        changeRole(owner, household, membership, "owner", 0).andExpect(status().isUnprocessableContent());
        changeRole(owner, household, membershipId(household, owner), "member", 0).andExpect(status().isForbidden());
        changeRole(owner, household, membership, "admin", 0).andExpect(status().isOk());
        changeRole(owner, household, membership, "member", 0).andExpect(status().isConflict());
        changeRole(owner, ownedHousehold(owner), membership, "member", 1).andExpect(status().isNotFound());
        assertEquals("admin", activeRole(household, target));
        jdbc.update("UPDATE household_member SET left_at = now() WHERE id = ?", membership);
        changeRole(owner, household, membership, "member", 1).andExpect(status().isNotFound());
    }

    private static final String ROSTER = "/api/v1/households/{id}/members";

    private UUID membershipId(UUID household, LoggedInUser user) {
        return jdbc.queryForObject("SELECT id FROM household_member WHERE household_id = ? AND user_id = ?",
                UUID.class, household, user.id());
    }

    private UUID ownedHousehold(LoggedInUser owner) {
        UUID household = jdbc.queryForObject(
                "INSERT INTO app_household (name, time_zone) VALUES ('Settings test', 'UTC') RETURNING id",
                UUID.class);
        addMember(household, owner, "owner");
        return household;
    }

    private void addMember(UUID household, LoggedInUser user, String role) {
        jdbc.update("INSERT INTO household_member (household_id, user_id, user_role) VALUES (?, ?, ?)",
                household, user.id(), role);
    }

    private String activeRole(UUID household, LoggedInUser user) {
        return jdbc.queryForObject("""
                SELECT user_role FROM household_member WHERE household_id = ? AND user_id = ? AND left_at IS NULL
                """, String.class, household, user.id());
    }

    private DocumentContext createInvite(LoggedInUser owner, UUID household) throws Exception {
        var result = mvc.perform(post("/api/v1/households/{id}/invitations", household).session(owner.session()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").isNotEmpty())
                .andReturn();
        return JsonPath.parse(result.getResponse().getContentAsString());
    }

    private ResultActions join(LoggedInUser user, String code) throws Exception {
        return mvc.perform(post("/api/v1/households/join").session(user.session())
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"));
    }

    private ResultActions changeRole(LoggedInUser caller, UUID household, UUID membership, String role, int version)
            throws Exception {
        return mvc.perform(patch(CHANGE_ROLE, household, membership).session(caller.session())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"role":"%s","expectedVersion":%d}
                        """.formatted(role, version)));
    }

    private UUID addHouseholdMembership(UUID userId, String createdAt, boolean left) {
        UUID householdId = jdbc.queryForObject("""
                INSERT INTO app_household (name, time_zone, created_at)
                VALUES ('Test home', 'Etc/UTC', ?::timestamptz)
                RETURNING id
                """, UUID.class, createdAt);
        jdbc.update("""
                INSERT INTO household_member (user_id, household_id, left_at)
                VALUES (?, ?, CASE WHEN ? THEN now() ELSE NULL END)
                """, userId, householdId, left);
        return householdId;
    }

    private LoggedInUser login(boolean verified) throws Exception {
        String suffix = UUID.randomUUID().toString();
        String email = suffix + "@example.test";
        String password = "household-test-password";
        UUID userId = jdbc.queryForObject("""
                INSERT INTO app_user (username, email, password_hash, verified_at)
                VALUES (?, ?, ?, CASE WHEN ? THEN now() ELSE NULL END)
                RETURNING id
                """, UUID.class, "http-" + suffix, email, encoder.encode(password), verified);

        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return new LoggedInUser(userId, "http-" + suffix, (MockHttpSession) result.getRequest().getSession(false));
    }

    private record LoggedInUser(UUID id, String username, MockHttpSession session) {}
}
