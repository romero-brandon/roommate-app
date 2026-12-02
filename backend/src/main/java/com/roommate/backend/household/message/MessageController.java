package com.roommate.backend.household.message;

import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiException;
import com.roommate.backend.common.ApiResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/households/{householdId}/messages")
public class MessageController {
    private final MessageService messages;

    public MessageController(MessageService messages) {
        this.messages = messages;
    }

    public record PostRequest(String body, MessageService.DateRange away) {}
    // A missing value should fail validation. Only an explicit false should unpin a post.
    public record PinRequest(Boolean pinned) {}

    @GetMapping
    public ApiResponse<MessageService.MessagePage> list(@AuthenticationPrincipal UUID userId,
            @PathVariable UUID householdId, @RequestParam(required = false) String cursor) {
        return ApiResponse.of(messages.list(new ActorContext(userId), householdId, cursor));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MessageView> post(@AuthenticationPrincipal UUID userId, @PathVariable UUID householdId,
            @RequestBody PostRequest request) {
        // The signed-in user is always the author, even if the browser sends an author ID.
        return ApiResponse.of(messages.post(new ActorContext(userId), householdId, request.body(), request.away()));
    }

    @PutMapping("/{messageId}/pin")
    public ApiResponse<MessageView> pin(@AuthenticationPrincipal UUID userId, @PathVariable UUID householdId,
            @PathVariable UUID messageId, @RequestBody PinRequest request) {
        if (request.pinned() == null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ValidationError", "Choose whether to pin the message");
        }
        return ApiResponse.of(messages.pin(new ActorContext(userId), householdId, messageId, request.pinned()));
    }
}
