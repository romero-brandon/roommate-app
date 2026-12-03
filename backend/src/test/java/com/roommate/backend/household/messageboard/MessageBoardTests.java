package com.roommate.backend.household.messageboard;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class MessageBoardTests {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    private MockMvc mvc;
    private UUID home;
    private UUID member;
    private String path;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        home = createHome();
        member = addMember(home, "member");
        path = "/api/v1/households/" + home + "/messages";
    }

    @Test
    void msg1MemberPostAppearsToAnotherMemberWithAuthorAndTime() throws Exception {
        UUID reader = addMember(home, "member");
        String body = "We're out of dish soap";
        publish(member, body).andExpect(status().isCreated());
        board(reader).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].body").value(body))
                .andExpect(jsonPath("$.data.items[0].authorName").value(member.toString()))
                .andExpect(jsonPath("$.data.items[0].createdAt").value(
                        jdbc.queryForObject("SELECT created_at FROM app_message WHERE household_id = ?",
                                java.sql.Timestamp.class, home).toInstant().toString()));
    }

    @Test
    void msg2OnlyTheValidLengthIsPosted() throws Exception {
        String limit = "a".repeat(2000);
        publish(member, "   ").andExpect(status().is(422));
        publish(member, limit).andExpect(status().isCreated());
        publish(member, limit + "a").andExpect(status().is(422));
        board(member).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].body").value(limit));
    }

    @Test
    void msg3BoardListsMessagesNewestFirst() throws Exception {
        seed(10);
        seed(12);
        seed(11);
        board(member).andExpect(jsonPath("$.data.items[*].body").value(contains("12", "11", "10")));
    }

    @Test
    void msg4AwayNoticeShowsDatesAndPreservesRotation() throws Exception {
        UUID chore = jdbc.queryForObject("""
                INSERT INTO app_chore (name, household_id) VALUES ('Dishes', ?) RETURNING id
                """, UUID.class, home);
        jdbc.update("""
                INSERT INTO chore_recurrence (chore_id, frequency, anchor_local, next_period, next_start,
                    due_offset_days, member_ids, next_member)
                VALUES (?, 'WEEKLY', '2030-11-20', 0, '2030-11-20', 1, ARRAY[?, ?]::uuid[], 0)
                """, chore, member, addMember(home, "admin"));
        String rotation = "SELECT to_jsonb(r)::text FROM chore_recurrence r WHERE chore_id = ?";
        String before = jdbc.queryForObject(rotation, String.class, chore);
        mvc.perform(post(path).with(as(member)).contentType(MediaType.APPLICATION_JSON).content("""
                {"body":"Visiting family","away":{"start":"2030-11-20","end":"2030-11-27"}}
                """)).andExpect(status().isCreated());
        board(member).andExpect(jsonPath("$.data.items[0].body").value("Visiting family"))
                .andExpect(jsonPath("$.data.items[0].awayStart").value("2030-11-20"))
                .andExpect(jsonPath("$.data.items[0].awayEnd").value("2030-11-27"));
        assertEquals(before, jdbc.queryForObject(rotation, String.class, chore));
    }

    @Test
    void msg5AdminPinsThreePostsAboveNewerPostsAndMemberCannotPin() throws Exception {
        UUID admin = addMember(home, "admin");
        UUID fourth = seed(13);
        pin(member, fourth).andExpect(status().isForbidden());
        for (int hour = 10; hour <= 12; hour++) {
            pin(admin, seed(hour)).andExpect(status().isOk());
        }
        pin(admin, fourth).andExpect(status().isConflict());
        board(member).andExpect(jsonPath("$.data.items[*].body").value(contains("12", "11", "10", "13")))
                .andExpect(jsonPath("$.data.items[*].pinned").value(contains(true, true, true, false)));
    }

    @Test
    void msg6OutsiderCannotReadOrPost() throws Exception {
        UUID outsider = addMember(createHome(), "member");
        seed(10);
        board(outsider).andExpect(status().isNotFound());
        publish(outsider, "Outsider post").andExpect(status().isNotFound());
        board(member).andExpect(jsonPath("$.data.items[*].body").value(contains("10")));
    }

    @Test
    void equalTimestampsAreOrderedByDescendingMessageId() throws Exception {
        List<String> ids = List.of(seed(10).toString(), seed(10).toString(), seed(10).toString());
        String[] expected = ids.stream().sorted(Comparator.reverseOrder()).toArray(String[]::new);
        board(member).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id").value(contains(expected)));
    }


    @Test
    void loadsThe51stMessageUsingTheNextCursor() throws Exception {
        UUID oldest = seed(10);
        for (int i = 0; i < 50; i++) {
            seed(11);
        }

        String firstPage = board(member).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(50))
                .andExpect(jsonPath("$.data.items[*].body").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("11"))))
                .andExpect(jsonPath("$.data.nextCursor").isString())
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(firstPage, "$.data.nextCursor");

        mvc.perform(get(path).with(as(member)).param("cursor", cursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id").value(contains(oldest.toString())))
                .andExpect(jsonPath("$.data.nextCursor").doesNotExist());
    }

    private UUID createHome() {
        return jdbc.queryForObject("""
                INSERT INTO app_household (name, time_zone) VALUES ('Board test', 'Etc/UTC') RETURNING id
                """, UUID.class);
    }

    private UUID addMember(UUID household, String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO app_user (id, username, email, password_hash) VALUES (?, ?, ?, 'test')",
                id, id.toString(), id + "@example.test");
        jdbc.update("INSERT INTO household_member (household_id, user_id, user_role) VALUES (?, ?, ?)",
                household, id, role);
        return id;
    }
    //message generation
    private UUID seed(int hour) {
        return jdbc.queryForObject("""
                INSERT INTO app_message (household_id, author_id, body, created_at)
                VALUES (?, ?, ?, ?::timestamptz) RETURNING id
                """, UUID.class, home, member, Integer.toString(hour), "2030-11-20T" + hour + ":00:00Z");
    }

    private RequestPostProcessor as(UUID user) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
    }

    private ResultActions board(UUID user) throws Exception {
        return mvc.perform(get(path).with(as(user)));
    }

    private ResultActions publish(UUID user, String body) throws Exception {
        return mvc.perform(post(path).with(as(user)).contentType(MediaType.APPLICATION_JSON)
                .content(tools.jackson.databind.json.JsonMapper.shared().writeValueAsString(java.util.Map.of("body", body))));
    }

    private ResultActions pin(UUID user, UUID message) throws Exception {
        return mvc.perform(put(path + "/{id}/pin", message).with(as(user))
                .contentType(MediaType.APPLICATION_JSON).content("{\"pinned\":true}"));
    }
}
