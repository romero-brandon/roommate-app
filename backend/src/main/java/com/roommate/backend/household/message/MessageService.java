package com.roommate.backend.household.message;

import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiException;
import com.roommate.backend.household.HouseholdRepository;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageService {
    private static final int PAGE_SIZE = 50;
    private static final int MAX_PINS = 3;

    private final MessageRepository messages;
    private final HouseholdRepository households;

    public MessageService(MessageRepository messages, HouseholdRepository households) {
        this.messages = messages;
        this.households = households;
    }

    public record DateRange(LocalDate start, LocalDate end) {}
    public record MessagePage(List<MessageView> items, String nextCursor) {}

    @Transactional
    public MessageView post(ActorContext actor, UUID householdId, String body, DateRange away) {
        UUID author = userId(actor);
        households.lockHousehold(householdId);
        requireMember(householdId, author);
        String text = body == null ? "" : body.strip();
        int length = text.codePointCount(0, text.length());
        if (length < 1 || length > 2000 || text.indexOf('\0') >= 0) {
            throw invalid("Message must contain 1 to 2000 characters of text");
        }
        if (away != null && (away.start() == null || away.end() == null || away.end().isBefore(away.start()))) {
            throw invalid("Away dates require a start date and an end date on or after it");
        }
        return messages.insert(householdId, author, text, away == null ? null : away.start(),
                away == null ? null : away.end());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MessagePage list(ActorContext actor, UUID householdId, String cursor) {
        requireMember(householdId, userId(actor));
        // The extra row tells us whether to offer another page, even when this one is full.
        List<MessageView> rows = messages.listPage(householdId, Cursor.parse(cursor), PAGE_SIZE + 1);
        if (rows.size() <= PAGE_SIZE) return new MessagePage(rows, null);
        List<MessageView> page = List.copyOf(rows.subList(0, PAGE_SIZE));
        MessageView last = page.getLast();
        return new MessagePage(page, (last.pinned() ? "1" : "0") + "/" + last.createdAt() + "/" + last.id());
    }

    // Remember where the last post fell in the board's sort order so the next page can pick up there.
    record Cursor(boolean pinned, Instant createdAt, UUID id) {
        static Cursor parse(String token) {
            if (token == null) return null;
            String[] parts = token.split("/", -1);
            if (parts.length != 3 || !("1".equals(parts[0]) || "0".equals(parts[0]))) {
                throw invalid("Invalid message cursor");
            }
            try {
                return new Cursor("1".equals(parts[0]), Instant.parse(parts[1]), UUID.fromString(parts[2]));
            } catch (DateTimeException | IllegalArgumentException ex) {
                throw invalid("Invalid message cursor");
            }
        }
    }

    @Transactional
    public MessageView pin(ActorContext actor, UUID household, UUID messageId, boolean pinned) {
        UUID user = userId(actor);
        // Two admins could both see one pin left. Take turns checking the limit and updating the board.
        households.lockHousehold(household);
        String role = requireMember(household, user);
        if (!"owner".equals(role) && !"admin".equals(role)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "Only household administrators can pin messages");
        }
        MessageView message = messages.find(household, messageId);
        if (message == null) throw messageNotFound();
        if (message.pinned() == pinned) return message;
        if (pinned && messages.countPinned(household) >= MAX_PINS) {
            throw new ApiException(HttpStatus.CONFLICT, "Conflict", "This household already has three pinned messages");
        }
        messages.setPinned(household, messageId, pinned);
        return messages.find(household, messageId);
    }

    private static UUID userId(ActorContext actor) {
        if (actor == null || actor.userId() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated", "Not logged in");
        }
        return actor.userId();
    }

    private String requireMember(UUID household, UUID user) {
        String role = households.findActiveRole(household, user);
        if (role == null) throw new ApiException(HttpStatus.NOT_FOUND, "HouseholdNotFound", "Household not found");
        return role;
    }

    private static ApiException messageNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "MessageNotFound", "Message not found");
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ValidationError", message);
    }
}
