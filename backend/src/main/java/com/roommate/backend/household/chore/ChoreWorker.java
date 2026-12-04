package com.roommate.backend.household.chore;

import com.roommate.backend.household.recurrence.RotationService;
import java.time.Clock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ChoreWorker {
    private final RotationService rotation;
    private final ChoreRequests requests;
    private final Clock clock;

    ChoreWorker(RotationService rotation, ChoreRequests requests, Clock clock) {
        this.rotation = rotation;
        this.requests = requests;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 15000, initialDelay = 15000)
    void run() {
        // use the same cutoff for both jobs in this run
        var now = clock.instant();
        rotation.generateDueOccurrences(now, 100);
        requests.prune(now);
    }
}
