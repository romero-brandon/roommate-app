package com.roommate.backend.household.recurrence;

import static com.roommate.backend.household.recurrence.RecurrenceCalculator.instant;
import static com.roommate.backend.household.recurrence.RecurrenceCalculator.period;

import com.roommate.backend.household.chore.CurrentHouseholdRepository;
import com.roommate.backend.household.chore.CurrentHouseholdService;
import com.roommate.backend.household.recurrence.RotationRepository.Rule;
import com.roommate.backend.household.recurrence.RotationRepository.Target;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RotationService {
    private final RotationRepository rules;
    private final CurrentHouseholdRepository chores;
    private final TransactionTemplate transactions;

    RotationService(RotationRepository rules, CurrentHouseholdRepository chores,
                    PlatformTransactionManager transactionManager) {
        this.rules = rules;
        this.chores = chores;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public List<UUID> validateMembers(UUID householdId, List<UUID> members) {
        if (members == null || members.isEmpty() || members.stream().anyMatch(id -> id == null)
                || new HashSet<>(members).size() != members.size()
                || members.stream().anyMatch(id -> !chores.isActiveMember(householdId, id))) {
            throw CurrentHouseholdService.invalid("Choose distinct active household members for the rotation");
        }
        // keep the submitted turn order when saving the rule
        return List.copyOf(members);
    }

    public void configure(UUID choreId, RecurrenceFrequency frequency, LocalDateTime anchor, ZoneId zone,
                   int periodIndex, int memberIndex, int dueOffsetDays, List<UUID> members) {
        rules.save(new Rule(choreId, frequency, anchor, periodIndex, instant(period(anchor, frequency, periodIndex), zone),
                dueOffsetDays, members, memberIndex, false, true));
    }

    public void disable(UUID choreId) {
        rules.disable(choreId);
    }

    public Rule rule(UUID choreId) {
        return rules.find(choreId).orElse(null);
    }

    public int generateDueOccurrences(Instant now, int batchLimit) {
        for (UUID householdId : rules.householdsWithDepartedAssignees(batchLimit)) {
            transactions.executeWithoutResult(tx -> {
                if (chores.lockHousehold(householdId).isPresent()) {
                    rules.clearDepartedAssignments(householdId);
                }
            });
        }

        int created = 0;
        for (int processed = 0; processed < batchLimit;) {
            // check again because an overdue rule can have another period ready
            List<Target> targets = rules.findWork(now, batchLimit - processed);
            if (targets.isEmpty()) break;
            for (Target target : targets) {
                if (Boolean.TRUE.equals(transactions.execute(tx -> generate(target, now)))) created++;
                processed++;
            }
        }
        return created;
    }

    private boolean generate(Target target, Instant now) {
        ZoneId zone = chores.lockHousehold(target.householdId()).orElse(null);
        if (zone == null) return false;
        // another worker or a request may have changed the rule before we got the lock
        Rule rule = rule(target.choreId());
        if (rule == null || !rule.enabled()) return false;
        List<UUID> active = rule.members().stream()
                .filter(member -> chores.isActiveMember(target.householdId(), member)).toList();
        if (active.size() != rule.members().size()) {
            // pause here so a manager can pick whose turn should follow the departure
            rules.save(new Rule(rule.choreId(), rule.frequency(), rule.anchor(), rule.nextPeriod(), rule.nextStart(),
                    rule.dueOffsetDays(), active, 0, true, true));
            return false;
        }
        if (rule.paused() || rule.nextStart().isAfter(now)) return false;

        UUID assignee = active.get(rule.nextMember());
        LocalDateTime localPeriod = period(rule.anchor(), rule.frequency(), rule.nextPeriod());
        // add the offset in local days so the due time stays steady across clock changes
        var occurrence = chores.insertOccurrence(rule.choreId(), instant(localPeriod.plusDays(rule.dueOffsetDays()), zone),
                assignee, rule.nextStart());
        // advance even if that scheduled occurrence was already in the database
        configure(rule.choreId(), rule.frequency(), rule.anchor(), zone, rule.nextPeriod() + 1,
                (rule.nextMember() + 1) % active.size(), rule.dueOffsetDays(), active);
        return occurrence.isPresent();
    }
}
