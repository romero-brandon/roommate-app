package com.roommate.backend.household.chore;

import com.roommate.backend.household.recurrence.RotationService;
import java.time.Clock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ChoreWorker {
    private final RotationService rotation;
    private final ChoreNotifications notifications;
    private final ChoreRequests requests;
    private final Clock clock;

    ChoreWorker(RotationService rotation, ChoreNotifications notifications, ChoreRequests requests, Clock clock) {
        this.rotation = rotation;
        this.notifications = notifications;
        this.requests = requests;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 15000, initialDelay = 15000)
    void run() {
        var now = clock.instant();
        rotation.generateDueOccurrences(now, 100);
        notifications.queueReminders(now);
        requests.prune(now);
    }
}
