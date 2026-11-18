package com.roommate.backend.household;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
    void createsHouseholdAndOwnerUsingTheLoginSession() throws Exception {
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
    void rejectsRequestsWithoutALoginSession() throws Exception {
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
    void requiresLoginToListHouseholds() throws Exception {
        mvc.perform(get("/api/v1/households"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("Unauthenticated"));
    }

    @Test
    void listsMembersAndManagesChoresInTheMostRecentlyCreatedActiveHousehold() throws Exception {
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
    void rejectsUsersWhoseEmailIsNotVerified() throws Exception {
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
    void returnsValidationErrorsForInvalidInput(String body) throws Exception {
        mvc.perform(post("/api/v1/households")
                        .session(login(true).session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("ValidationError"))
                .andExpect(jsonPath("$.error.message").isString());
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
        return new LoggedInUser(userId, (MockHttpSession) result.getRequest().getSession(false));
    }

    private record LoggedInUser(UUID id, MockHttpSession session) {}
}
