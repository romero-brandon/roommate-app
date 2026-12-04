package com.roommate.backend.household;

import com.roommate.backend.account.User;
import com.roommate.backend.account.UserRepository;
import com.roommate.backend.common.ActorContext;
import com.roommate.backend.common.ApiException;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class HouseholdService {
    private final UserRepository users;
    private final HouseholdRepository households;
    private static final Duration INVITE_LIFETIME = Duration.ofDays(7);
    private final SecureRandom random = new SecureRandom();

    public HouseholdService(UserRepository users, HouseholdRepository households) {
        this.users = users;
        this.households = households;
    }

    // Owner makes an invite code, only the hash gets saved
    @Transactional
    public InvitationView createInvitation(ActorContext actor, UUID householdId) {
        if (users.findById(actor.userId()).isEmpty()) {
            throw unauthenticated();
        }

        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }
        requireOwner(householdId, actor.userId());

        String code = generateCode();
        String codeHash = hashInviteCode(code);
        Instant expiresAt = Instant.now().plus(INVITE_LIFETIME);

        UUID invitationId = households.createInvitation(
                householdId, actor.userId(), codeHash, expiresAt);

        // The plain code is only returned here. Only the hash is stored.
        return new InvitationView(invitationId, code, expiresAt);
    }

    // Joins the household the code belongs to (404 bad code, 410 expired/revoked, 409 already in)
    @Transactional
    public HouseholdSummary joinHousehold(ActorContext actor, String code) {
        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }
        if (code == null || code.isBlank()) {
            throw invalid("Invite code is required");
        }

        // Codes are stored hashed, so hash what they typed to look it up
        HouseholdRepository.InvitationLookup invite =
                households.findInvitationByHash(hashInviteCode(code.strip()));

        if (invite == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "InvitationNotFound",
                    "That invite code is not valid");
        }
        if (invite.revoked() || invite.expired()) {
            throw new ApiException(HttpStatus.GONE, "InvitationExpired",
                    "That invite code has expired or been revoked");
        }

        UUID householdId = invite.householdId();
        UUID userId = actor.userId();

        if (households.findActiveRole(householdId, userId) != null) {
            throw new ApiException(HttpStatus.CONFLICT, "AlreadyMember",
                    "You are already in this household");
        }

        // They might have left before, so reuse the old row instead of adding a new one
        if (households.hasMembershipRow(householdId, userId)) {
            households.reactivateMember(householdId, userId);
        } else {
            households.addMember(householdId, userId);
        }

        return households.findForUser(householdId, userId);
    }

    @Transactional
    public void revokeInvitation(ActorContext actor, UUID householdId, UUID invitationId) {
        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }
        requireOwner(householdId, actor.userId());

        int updated = households.revokeInvitation(householdId, invitationId);
        if (updated == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "InvitationNotFound",
                    "No active invitation found");
        }
    }

    // Non members get 404 not 403 so we don't reveal the household exists
    private void requireOwner(UUID householdId, UUID userId) {
        String role = households.findActiveRole(householdId, userId);
        if (role == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HouseholdNotFound",
                    "Household not found");
        }
        if (!role.equals("owner")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NotOwner",
                    "Only the household owner can do this");
        }
    }

    private String generateCode() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashInviteCode(String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash); // 64 chars, fits VARCHAR(64)
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    @Transactional
    public HouseholdView createHousehold(ActorContext actor, String name, String timeZone) {
        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }

        User user = users.findById(actor.userId()).orElseThrow(this::unauthenticated);
        if (user.getVerifiedAt() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EmailNotVerified",
                    "Verify your email before creating a household");
        }

        String householdName = name == null ? "" : name.strip();
        int nameLength = householdName.codePointCount(0, householdName.length());
        if (nameLength < 1 || nameLength > 80) {
            throw invalid("Household name must be 1 to 80 characters");
        }
        if (timeZone == null || !ZoneId.getAvailableZoneIds().contains(timeZone)) {
            throw invalid("Time zone must be a valid IANA zone");
        }

        // Keep both writes together so a failed owner assignment rolls back the new household too.
        HouseholdView household = households.create(householdName, timeZone);
        households.addOwner(household.id(), user.getId());
        return household;
    }

    public List<HouseholdSummary> listHouseholds(ActorContext actor) {
        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }
        return households.listForUser(actor.userId());
    }

    public HouseholdSummary getHousehold(ActorContext actor, UUID householdId) {
        if (actor == null || actor.userId() == null) {
            throw unauthenticated();
        }

        HouseholdSummary household = households.findForUser(householdId, actor.userId());
        if (household == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "HouseholdNotFound",
                    "Household not found");
        }
        return household;
    }

    public record MemberPage(List<MembershipView> items, UUID nextCursor) {}

    public MemberPage listMembers(ActorContext actor, UUID householdId, UUID cursor) {
        getHousehold(actor, householdId);
        int pageSize = 50;
        List<MembershipView> members = households.listMembers(householdId, cursor, pageSize + 1);
        if (members.size() <= pageSize) return new MemberPage(members, null);
        List<MembershipView> page = members.subList(0, pageSize);
        return new MemberPage(page, page.getLast().id());
    }

    @Transactional
    public MembershipView setRole(ActorContext actor, UUID householdId, UUID memberId, String role, Integer expectedVersion) {
        if (actor == null || actor.userId() == null) throw unauthenticated();
        households.lockHousehold(householdId);
        requireOwner(householdId, actor.userId());
        MembershipView member = households.lockMember(householdId, memberId);
        if (member == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "MemberNotFound", "Household member not found");
        }
        if ("owner".equals(member.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Forbidden", "The owner's role cannot be changed");
        }
        if (!"admin".equals(role) && !"member".equals(role)) throw invalid("Choose Administrator or Member");
        if (expectedVersion == null || expectedVersion < 0) throw invalid("A membership version is required");
        if (member.version() != expectedVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "Conflict", "The membership changed. Refresh the page and try again.");
        }
        if (role.equals(member.role())) return member;
        return households.updateRole(householdId, memberId, role);
    }

    private ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated", "Not logged in");
    }

    private ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ValidationError", message);
    }
}
