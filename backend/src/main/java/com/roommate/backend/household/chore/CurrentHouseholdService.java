package com.roommate.backend.household.chore;

import static com.roommate.backend.household.recurrence.RecurrenceCalculator.instant;

import com.roommate.backend.common.ApiException;
import com.roommate.backend.household.chore.CurrentHouseholdRepository.Occurrence;
import com.roommate.backend.household.current.HouseholdMemberResponse;
import com.roommate.backend.household.recurrence.RecurrenceFrequency;
import com.roommate.backend.household.recurrence.RotationService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CurrentHouseholdService {
    private final CurrentHouseholdRepository chores;
    private final RotationService rotation;
    private final ChoreRequests requests;
    private final Clock clock;

    public CurrentHouseholdService(CurrentHouseholdRepository chores, RotationService rotation,
                                   ChoreRequests requests, Clock clock) {
        this.chores = chores;
        this.rotation = rotation;
        this.requests = requests;
        this.clock = clock;
    }

    public List<HouseholdMemberResponse> getMembers(UUID userId) {
        return chores.findCurrentMembers(userId);
    }

    public ChoreOptions getOptions(UUID userId, String selection) {
        ChoreScope scope = scope(userId, selection, false);
        return new ChoreOptions(scope.zone().getId(), scope.canManage(), chores.findMembers(scope.householdId()));
    }

    @Transactional
    public UUID createChore(UUID userId, CreateChoreRequest request) {
        return createChore(userId, "current", request);
    }

    @Transactional
    public UUID createChore(UUID userId, String selection, CreateChoreRequest request) {
        return createChore(userId, selection, request, null);
    }

    @Transactional
    public UUID createChore(UUID userId, String selection, CreateChoreRequest request, String requestKey) {
        ChoreScope scope = scope(userId, selection, true);
        scope.requireManager();
        return requests.once(scope.householdId(), userId, "create", requestKey, request, UUID.class, clock.instant(),
                () -> createChore(userId, scope, request));
    }

    private UUID createChore(UUID userId, ChoreScope scope, CreateChoreRequest request) {
        String name = validateText(request.name(), request.description());
        Instant due = dueDate(scope, request.dueDate());
        RecurrenceFrequency frequency = Objects.requireNonNullElse(request.recurrence(), RecurrenceFrequency.NONE);
        List<UUID> members = List.of();
        UUID assignee = request.assigneeId();
        if (frequency != RecurrenceFrequency.NONE) {
            if (due == null) throw invalid("Choose the first due date for a recurring chore");
            List<UUID> input = request.rotationMemberIds();
            // a single assignee can stand in for an omitted rotation list
            if ((input == null || input.isEmpty()) && assignee != null) input = List.of(assignee);
            members = rotation.validateMembers(scope.householdId(), input);
            assignee = members.getFirst();
        } else {
            requireAssignee(scope, assignee);
        }

        UUID choreId = chores.insertChore(scope.householdId(), userId, name, request.description());
        Instant firstPeriod = members.isEmpty() ? null : due;
        chores.insertOccurrence(choreId, due, assignee, firstPeriod).orElseThrow();
        if (!members.isEmpty()) {
            // the first task already exists, so the worker starts with the next period and turn
            rotation.configure(choreId, frequency, request.dueDate(), scope.zone(), 1, 1 % members.size(), 0, members);
        }
        return choreId;
    }

    public List<ChoreResponse> getChores(UUID userId) {
        return getChores(userId, "current", false);
    }

    public List<ChoreResponse> getChores(UUID userId, String selection, boolean mine) {
        ChoreScope scope = scope(userId, selection, false);
        // every row in the response uses the same time for overdue and undo checks
        Instant now = clock.instant();
        return chores.findChores(scope.householdId(), mine ? userId : null).stream()
                .map(occurrence -> occurrence.view(now)).toList();
    }

    @Transactional
    public ChoreResponse edit(UUID userId, String selection, UUID id, EditRequest request) {
        ChoreScope scope = scope(userId, selection, true);
        Occurrence occurrence = occurrence(scope, id);
        requireEditor(scope, occurrence, userId);
        checkVersion(occurrence, request.version());
        requireUnfinished(occurrence);
        String name = validateText(request.name(), request.description());
        var oldDue = occurrence.dueDate();
        // keep the exact saved instant if the due time shown to the user stayed the same
        Instant newDue = oldDue != null
                && oldDue.atZoneSameInstant(scope.zone()).toLocalDateTime().equals(request.dueDate())
                ? oldDue.toInstant() : dueDate(scope, request.dueDate());
        chores.edit(occurrence, name, request.description(), newDue);
        return occurrence(scope, id).view(clock.instant());
    }

    @Transactional
    public ChoreResponse assign(UUID userId, String selection, UUID id, AssignRequest request) {
        ChoreScope scope = scope(userId, selection, true);
        Occurrence occurrence = occurrence(scope, id);
        scope.requireManager();
        checkVersion(occurrence, request.version());
        requireUnfinished(occurrence);
        requireAssignee(scope, request.assigneeId());
        // assigning the same person again should leave the version alone
        if (!Objects.equals(occurrence.assigneeId(), request.assigneeId())) {
            chores.assign(id, request.assigneeId());
        }
        return occurrence(scope, id).view(clock.instant());
    }

    @Transactional
    public ChoreResponse complete(UUID userId, String selection, UUID id, Integer version) {
        return complete(userId, selection, id, version, null);
    }

    @Transactional
    public ChoreResponse complete(UUID userId, String selection, UUID id, Integer version, String requestKey) {
        ChoreScope scope = scope(userId, selection, true);
        return requests.once(scope.householdId(), userId, "complete/" + id, requestKey, version,
                ChoreResponse.class, clock.instant(), () -> complete(userId, scope, id, version));
    }

    private ChoreResponse complete(UUID userId, ChoreScope scope, UUID id, Integer version) {
        Occurrence occurrence = occurrence(scope, id);
        requireCompleter(scope, occurrence, userId);
        checkVersion(occurrence, version);
        completeOccurrence(userId, occurrence);
        return occurrence(scope, id).view(clock.instant());
    }

    @Transactional
    public void completeLegacy(UUID userId, UUID choreId) {
        ChoreScope scope = scope(userId, "current", true);
        // the old endpoint only has the series id and needs a single matching task
        List<Occurrence> matches = chores.findSeriesOccurrences(scope.householdId(), choreId);
        if (matches.isEmpty()) throw notFound();
        if (matches.size() != 1) throw conflict("Select the individual occurrence of this chore");
        Occurrence occurrence = matches.getFirst();
        requireCompleter(scope, occurrence, userId);
        completeOccurrence(userId, occurrence);
    }

    private void completeOccurrence(UUID userId, Occurrence occurrence) {
        requireUnfinished(occurrence);
        Instant now = clock.instant();
        chores.setCompleted(occurrence.id(), now);
        chores.appendCompletion(occurrence, userId, now, null);
    }

    @Transactional
    public ChoreResponse undo(UUID userId, String selection, UUID id, Integer version) {
        return undo(userId, selection, id, version, null);
    }

    @Transactional
    public ChoreResponse undo(UUID userId, String selection, UUID id, Integer version, String requestKey) {
        ChoreScope scope = scope(userId, selection, true);
        return requests.once(scope.householdId(), userId, "undo/" + id, requestKey, version,
                ChoreResponse.class, clock.instant(), () -> undo(userId, scope, id, version));
    }

    private ChoreResponse undo(UUID userId, ChoreScope scope, UUID id, Integer version) {
        Occurrence occurrence = occurrence(scope, id);
        requireCompleter(scope, occurrence, userId);
        checkVersion(occurrence, version);
        Instant now = clock.instant();
        if (!occurrence.canUndo(now)) {
            throw conflict("This completion can no longer be undone");
        }
        UUID previous = chores.findActiveCompletion(id).orElseThrow(() -> conflict("No active completion"));
        // reopen the task and keep both actions visible in the history
        chores.setCompleted(id, null);
        chores.appendCompletion(occurrence, userId, now, previous);
        return occurrence(scope, id).view(now);
    }

    @Transactional
    public ChoreResponse cancel(UUID userId, String selection, UUID id, Integer version) {
        ChoreScope scope = scope(userId, selection, true);
        Occurrence occurrence = occurrence(scope, id);
        requireEditor(scope, occurrence, userId);
        checkVersion(occurrence, version);
        if (occurrence.canceledAt() != null) throw conflict("This occurrence is already canceled");
        Instant now = clock.instant();
        chores.cancel(id, now);
        return occurrence(scope, id).view(now);
    }

    @Transactional
    public void cancelSeries(UUID userId, String selection, UUID choreId) {
        managedSeries(userId, selection, choreId);
        rotation.disable(choreId);
        chores.cancelUnfinishedSeries(choreId, clock.instant());
    }

    @Transactional
    public void configureRotation(UUID userId, String selection, UUID choreId, RotationRequest request) {
        ChoreScope scope = managedSeries(userId, selection, choreId);
        if (request.frequency() == null) throw invalid("Choose a recurrence");
        if (request.frequency() == RecurrenceFrequency.NONE) {
            rotation.disable(choreId);
            return;
        }
        var existing = rotation.rule(choreId);
        // resuming takes an explicit choice about whose turn comes next
        if (existing != null && existing.enabled() && existing.paused()) {
            throw conflict("Resume the paused rotation with an explicit next member");
        }
        scheduleRotation(scope, choreId, request.frequency(), request.start(), request.dueOffsetDays(),
                request.members(), null);
    }

    @Transactional
    public void resumeRotation(UUID userId, String selection, UUID choreId, ResumeRequest request) {
        ChoreScope scope = managedSeries(userId, selection, choreId);
        var rule = rotation.rule(choreId);
        if (rule == null || !rule.enabled() || !rule.paused()) throw conflict("This rotation is not paused");
        if (request.nextMember() == null) throw invalid("Choose the member whose turn is next");
        scheduleRotation(scope, choreId, rule.frequency(), request.start(), rule.dueOffsetDays(),
                request.members(), request.nextMember());
    }

    private void scheduleRotation(ChoreScope scope, UUID choreId, RecurrenceFrequency frequency, LocalDateTime start,
                                  Integer dueOffsetDays, List<UUID> proposedMembers, UUID nextMember) {
        if (start == null || !instant(start, scope.zone()).isAfter(clock.instant())) {
            throw invalid("Choose a future start in the household time zone");
        }
        int dueOffset = Objects.requireNonNullElse(dueOffsetDays, 0);
        if (dueOffset < 0) throw invalid("The due offset cannot be negative");
        List<UUID> members = rotation.validateMembers(scope.householdId(), proposedMembers);
        // a new rotation starts at the top of the list unless a next member was picked
        int next = nextMember == null ? 0 : members.indexOf(nextMember);
        if (next < 0) throw invalid("The next member must be in the rotation");
        rotation.configure(choreId, frequency, start, scope.zone(), 0, next, dueOffset, members);
    }

    public List<HistoryItem> history(UUID userId, String selection) {
        return chores.history(scope(userId, selection, false).householdId());
    }

    private ChoreScope managedSeries(UUID userId, String selection, UUID choreId) {
        ChoreScope scope = scope(userId, selection, true);
        boolean canceled = chores.seriesCanceled(scope.householdId(), choreId)
                .orElseThrow(CurrentHouseholdService::notFound);
        scope.requireManager();
        if (canceled) throw conflict("This series is canceled");
        return scope;
    }

    private ChoreScope scope(UUID userId, String selection, boolean write) {
        UUID householdId;
        if ("current".equals(selection)) {
            householdId = chores.findCurrentHouseholdId(userId).orElseThrow(CurrentHouseholdService::notFound);
        } else {
            try {
                householdId = UUID.fromString(selection);
            } catch (IllegalArgumentException ignored) {
                throw notFound();
            }
        }
        // take the lock before reading membership for a write
        if (write && chores.lockHousehold(householdId).isEmpty()) throw notFound();
        return chores.findScope(householdId, userId).orElseThrow(CurrentHouseholdService::notFound);
    }

    private Occurrence occurrence(ChoreScope scope, UUID id) {
        return chores.findOccurrence(scope.householdId(), id).orElseThrow(CurrentHouseholdService::notFound);
    }

    private void requireAssignee(ChoreScope scope, UUID id) {
        if (id != null && !chores.isActiveMember(scope.householdId(), id)) {
            throw invalid("The assignee must be an active member of this household");
        }
    }

    private void requireEditor(ChoreScope scope, Occurrence occurrence, UUID userId) {
        if (!scope.canManage() && !userId.equals(occurrence.creatorId()) && !userId.equals(occurrence.assigneeId())) {
            throw forbidden("Only the creator, assignee, or a household administrator can change this occurrence");
        }
    }

    private void requireCompleter(ChoreScope scope, Occurrence occurrence, UUID userId) {
        if (!scope.canManage() && !userId.equals(occurrence.assigneeId())) {
            throw forbidden("Only the assignee or a household administrator can complete or undo this occurrence");
        }
        if (occurrence.assigneeId() == null) throw conflict("Assign this occurrence before completing it");
    }

    private void checkVersion(Occurrence occurrence, Integer version) {
        // catch changes made since the client loaded this occurrence
        if (version == null) throw invalid("The occurrence version is required");
        if (version != occurrence.version()) throw conflict("The occurrence changed. Refresh and try again");
    }

    private void requireUnfinished(Occurrence occurrence) {
        if (occurrence.completedAt() != null || occurrence.canceledAt() != null) {
            throw conflict("This occurrence is already completed or canceled");
        }
    }

    private String validateText(String name, String description) {
        String trimmed = name == null ? "" : name.strip();
        int length = trimmed.codePointCount(0, trimmed.length());
        if (length < 2 || length > 60) throw invalid("Chore name must be 2 to 60 characters");
        if (description != null && description.codePointCount(0, description.length()) > 500) {
            throw invalid("Description must be 500 characters or fewer");
        }
        return trimmed;
    }

    private Instant dueDate(ChoreScope scope, LocalDateTime date) {
        if (date == null) return null;
        // compare calendar dates where the household lives
        if (date.toLocalDate().isBefore(LocalDate.now(clock.withZone(scope.zone())))) {
            throw invalid("Due date cannot be before today in the household time zone");
        }
        return instant(date, scope.zone());
    }

    public static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ValidationError", message);
    }

    private static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "Forbidden", message);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NotFound", "Household or chore not found");
    }

    private static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "Conflict", message);
    }

    public record ChoreOptions(String timeZone, boolean canManage, List<HouseholdMemberResponse> members) {}
    public record HistoryItem(UUID id, String kind, String choreName, String actorName, String assigneeName,
                              OffsetDateTime occurredAt, boolean undone, boolean canceled) {}
    public record EditRequest(String name, String description, LocalDateTime dueDate, Integer version) {}
    public record AssignRequest(UUID assigneeId, Integer version) {}
    public record RotationRequest(RecurrenceFrequency frequency, LocalDateTime start, Integer dueOffsetDays,
                                  List<UUID> members) {}
    public record ResumeRequest(LocalDateTime start, List<UUID> members, UUID nextMember) {}
}
