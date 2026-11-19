package com.roommate.backend.household.chore;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roommate.backend.common.ApiException;
import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import com.roommate.backend.household.recurrence.RotationService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ChoreWorkflowTests {
    private static final Instant NOW = Instant.parse("2026-11-20T04:30:00Z");
    private static final LocalDateTime FIRST_DUE = LocalDateTime.parse("2026-11-21T09:00");
    private static final String SCHEMA = "chore_workflow_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void isolateWorkerQueries(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.schemas", () -> SCHEMA);
        properties.add("spring.datasource.hikari.data-source-properties.currentSchema", () -> SCHEMA);
    }

    @Autowired private CurrentHouseholdService service;
    @Autowired private RotationService rotation;
    @Autowired private ChoreNotifications notifications;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder encoder;
    @Autowired private WebApplicationContext web;

    private UUID household;
    private UUID owner;
    private UUID maya;
    private UUID noah;

    @BeforeEach
    void setUp() {
        household = jdbc.queryForObject("""
                INSERT INTO app_household (name, time_zone) VALUES ('Test home', 'America/New_York') RETURNING id
                """, UUID.class);
        owner = member("owner");
        maya = member("member");
        noah = member("member");
    }

    @Test
    void ro2Ro3CatchesUpInOrderAndCompletesExactlyOneOccurrence() {
        String scope = household.toString();
        UUID chore = recurringChore();
        Instant later = Instant.parse("2026-12-06T00:00:00Z");

        assertEquals(2, rotation.generateDueOccurrences(later, 100));
        assertEquals(0, rotation.generateDueOccurrences(later, 100));

        List<ChoreResponse> occurrences = service.getChores(owner, scope, false);
        assertEquals(List.of(maya, noah, maya), occurrences.stream().map(ChoreResponse::assigneeId).toList());
        assertEquals(List.of(chore, chore, chore), occurrences.stream().map(ChoreResponse::id).toList());
        assertEquals(3, occurrences.stream().map(ChoreResponse::occurrenceId).distinct().count());
        assertEquals(2, service.getChores(maya, scope, true).size());

        ChoreResponse first = occurrences.getFirst();
        service.complete(maya, scope, first.occurrenceId(), first.version());
        assertEquals(List.of("COMPLETED", "OPEN", "OPEN"),
                service.getChores(owner, scope, false).stream().map(ChoreResponse::status).toList());
        assertEquals(3, jdbc.queryForObject("""
                SELECT count(*) FROM chore_email_job j JOIN app_chore_occurrence o ON o.id = j.occurrence_id
                WHERE j.kind = 'ASSIGNMENT' AND o.chore_id = ?
                """, Integer.class, chore));
    }

    @Test
    void ro6PausesOnDepartureAndResumesWithoutBackfillingPausedWeeks() {
        UUID chore = recurringChore();
        jdbc.update("UPDATE household_member SET left_at = now() WHERE household_id = ? AND user_id = ?", household, noah);
        assertEquals(0, rotation.generateDueOccurrences(Instant.parse("2026-12-06T00:00:00Z"), 100));
        assertTrue(rotation.rule(chore).paused());

        service.resumeRotation(owner, household.toString(), chore, new CurrentHouseholdService.ResumeRequest(
                LocalDateTime.parse("2026-12-12T09:00"), List.of(maya), maya));
        assertEquals(1, rotation.generateDueOccurrences(Instant.parse("2026-12-13T00:00:00Z"), 100));
        assertEquals(List.of(21, 12), service.getChores(owner, household.toString(), false).stream()
                .map(item -> item.dueDate().getDayOfMonth()).toList());
    }

    @Test
    void ch2Ch4Ch10ValidatesRolesHouseholdDateAndAssigneeBeforeCreating() {
        String scope = household.toString();
        UUID outsider = user();
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () ->
                service.createChore(maya, scope, new CreateChoreRequest("Vacuum", null, FIRST_DUE, null))).getStatus());
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, assertThrows(ApiException.class, () ->
                service.createChore(owner, scope, new CreateChoreRequest("Vacuum", null, FIRST_DUE, outsider))).getStatus());
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, assertThrows(ApiException.class, () ->
                service.createChore(owner, scope, new CreateChoreRequest("Vacuum", null,
                        LocalDateTime.parse("2026-11-18T23:45"), null))).getStatus());
        assertTrue(service.getChores(owner, scope, false).isEmpty());

        service.createChore(owner, scope, new CreateChoreRequest("Vacuum", null,
                LocalDateTime.parse("2026-11-19T23:45"), null));
        assertEquals(Instant.parse("2026-11-20T04:45:00Z"),
                service.getChores(owner, scope, false).getFirst().dueDate().toInstant());
    }

    @Test
    void co3Sec2EnforcesOccurrencePermissionsAcrossHttp() throws Exception {
        UUID outsider = user();
        recurringChore();
        var first = service.getChores(owner, household.toString(), false).getFirst();
        var mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        String endpoint = "/api/v1/households/{household}/occurrences/{occurrence}/complete";
        mvc.perform(post(endpoint, household, first.occurrenceId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}").session(login(mvc, noah)))
                .andExpect(status().isForbidden());
        mvc.perform(post(endpoint, household, first.occurrenceId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}").session(login(mvc, outsider)))
                .andExpect(status().isNotFound());
        mvc.perform(post(endpoint, household, first.occurrenceId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}").session(login(mvc, owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        assertEquals(username(owner), service.history(maya, household.toString()).getFirst().actorName());
    }

    @Test
    void co6RefusesUndoOutsideTheCompletionWindow() {
        String scope = household.toString();
        var input = new CreateChoreRequest("Vacuum", null, FIRST_DUE, maya);
        service.createChore(owner, scope, input);
        var occurrence = service.getChores(owner, scope, false).getFirst();
        var completed = service.complete(maya, scope, occurrence.occurrenceId(), occurrence.version());
        jdbc.update("UPDATE app_chore_occurrence SET completed_at = ? WHERE id = ?",
                NOW.minusSeconds(25 * 3600).atOffset(ZoneOffset.UTC), completed.occurrenceId());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.undo(maya, scope, completed.occurrenceId(), completed.version())).getStatus());
        assertEquals("COMPLETED", service.getChores(owner, scope, false).getFirst().status());
        assertEquals(1, service.history(maya, scope).size());
    }

    @Test
    void co5Hi2EditsAssignsUndoesAndCancelsWithoutRemovingHistory() {
        String scope = household.toString();
        UUID chore = recurringChore();
        var first = service.getChores(owner, scope, false).getFirst();
        UUID id = first.occurrenceId();
        var edited = service.edit(maya, scope, id, new CurrentHouseholdService.EditRequest(
                "Take out recycling", null, FIRST_DUE, first.version()));
        var assigned = service.assign(owner, scope, id, new CurrentHouseholdService.AssignRequest(noah, edited.version()));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.complete(noah, scope, id, edited.version())).getStatus());
        var completed = service.complete(noah, scope, id, assigned.version());
        var reopened = service.undo(noah, scope, id, completed.version());
        assertEquals("OPEN", reopened.status());
        service.cancel(noah, scope, id, reopened.version());

        var history = service.history(owner, scope);
        assertEquals(2, history.size());
        assertTrue(history.stream().allMatch(CurrentHouseholdService.HistoryItem::canceled));
        assertTrue(history.stream().anyMatch(event -> event.kind().equals("COMPLETE") && event.undone()));
        assertEquals(1, rotation.generateDueOccurrences(Instant.parse("2026-11-29T00:00:00Z"), 100));
        service.cancelSeries(owner, scope, chore);
        assertEquals(0, rotation.generateDueOccurrences(Instant.parse("2026-12-06T00:00:00Z"), 100));
        assertEquals(List.of("CANCELED", "CANCELED"),
                service.getChores(owner, scope, false).stream().map(ChoreResponse::status).toList());
    }

    @Test
    void sec3QueuesEachReminderOnceAndSkipsCompletedChores() {
        UUID chore = recurringChore();
        Instant beforeDue = Instant.parse("2026-11-21T12:00:00Z");
        notifications.queueReminders(beforeDue);
        notifications.queueReminders(beforeDue);
        assertEquals(1, reminderCount(chore));
        var first = service.getChores(owner, household.toString(), false).getFirst();
        service.complete(maya, household.toString(), first.occurrenceId(), first.version());
        notifications.queueReminders(Instant.parse("2026-11-22T00:00:00Z"));
        assertEquals(1, reminderCount(chore));
    }

    @Test
    void replaysCreateAndCompleteRequestsWithoutRepeatingTheirWrites() {
        String scope = household.toString();
        var input = new CreateChoreRequest("Vacuum", null, FIRST_DUE, maya);
        UUID chore = service.createChore(owner, scope, input, "create-1");
        assertEquals(chore, service.createChore(owner, scope, input, "create-1"));
        assertEquals(1, service.getChores(owner, scope, false).size());

        var occurrence = service.getChores(owner, scope, false).getFirst();
        UUID id = occurrence.occurrenceId();
        var completed = service.complete(maya, scope, id, occurrence.version(), "complete-1");
        assertEquals(completed, service.complete(maya, scope, id, occurrence.version(), "complete-1"));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.complete(maya, scope, id, completed.version(), "complete-1")).getStatus());
        assertEquals(1, service.history(owner, scope).size());
    }

    @Test
    void ch9DispatchesCurrentAssignmentOnceAndSuppressesWorkForCompletedChores() {
        String scope = household.toString();
        UUID firstChore = service.createChore(owner, scope, new CreateChoreRequest("Vacuum", null, FIRST_DUE, maya));
        UUID secondChore = service.createChore(owner, scope, new CreateChoreRequest("Dust", null, FIRST_DUE, maya));
        var tasks = service.getChores(owner, scope, false);
        var completed = tasks.stream().filter(task -> task.id().equals(secondChore)).findFirst().orElseThrow();
        service.complete(maya, scope, completed.occurrenceId(), completed.version());
        jdbc.update("""
                UPDATE chore_email_job j SET available_at = ?
                FROM app_chore_occurrence o WHERE j.occurrence_id = o.id AND o.chore_id IN (?, ?)
                """, NOW.atOffset(ZoneOffset.UTC), firstChore, secondChore);

        String endpoint = "https://email.example.test/send";
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        UUID deliveryId = jdbc.queryForObject("""
                SELECT j.id FROM chore_email_job j JOIN app_chore_occurrence o ON o.id = j.occurrence_id
                WHERE o.chore_id = ?
                """, UUID.class, firstChore);
        server.expect(requestTo(endpoint)).andExpect(header("Idempotency-Key", deliveryId.toString()))
                .andRespond(withSuccess());
        var dispatcher = new ChoreEmailDispatcher(notifications, Clock.fixed(NOW, ZoneOffset.UTC),
                endpoint, "", builder.build());

        dispatcher.dispatch();
        dispatcher.dispatch();

        server.verify();
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "SELECT delivered_at IS NOT NULL FROM chore_email_job WHERE id = ?", Boolean.class, deliveryId));
        assertEquals(Boolean.TRUE, jdbc.queryForObject("""
                SELECT j.suppressed_at IS NOT NULL FROM chore_email_job j
                JOIN app_chore_occurrence o ON o.id = j.occurrence_id WHERE o.chore_id = ?
                """, Boolean.class, secondChore));
    }

    private int reminderCount(UUID chore) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM chore_email_job j JOIN app_chore_occurrence o ON o.id = j.occurrence_id
                WHERE o.chore_id = ? AND j.kind <> 'ASSIGNMENT'
                """, Integer.class, chore);
    }

    private UUID recurringChore() {
        return service.createChore(owner, household.toString(), new CreateChoreRequest(
                "Take out trash", null, FIRST_DUE, null, RecurrenceFrequency.WEEKLY, List.of(maya, noah)));
    }

    private UUID member(String role) {
        UUID id = user();
        jdbc.update("INSERT INTO household_member (user_id, household_id, user_role) VALUES (?, ?, ?)",
                id, household, role);
        return id;
    }

    private UUID user() {
        String name = "chore-" + UUID.randomUUID();
        return jdbc.queryForObject("""
                INSERT INTO app_user (username, email, password_hash, verified_at)
                VALUES (?, ?, 'test-hash', now()) RETURNING id
                """, UUID.class, name, name + "@example.test");
    }

    private String username(UUID id) {
        return jdbc.queryForObject("SELECT username FROM app_user WHERE id = ?", String.class, id);
    }

    private MockHttpSession login(MockMvc mvc, UUID id) throws Exception {
        String email = username(id) + "@example.test";
        String password = "chore-workflow-test-password";
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", encoder.encode(password), id);
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    @TestConfiguration
    static class WorkflowTestConfig {
        @Bean
        @Primary
        Clock fixedChoreClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        DisposableBean testSchemaCleanup(JdbcTemplate jdbc) {
            return () -> jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        }
    }
}
