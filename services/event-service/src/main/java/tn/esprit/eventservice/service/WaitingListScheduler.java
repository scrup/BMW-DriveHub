package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class WaitingListScheduler {

    private final WaitingListAllocator waitingListAllocator;

    @Scheduled(fixedDelayString = "${event.waiting-list.expiration-check-ms:60000}")
    public void expireAndReallocateOffers() {
        int expired = waitingListAllocator.processExpiredOffers();
        if (expired > 0) {
            log.debug("Waiting list scheduler processed {} expired offer(s)", expired);
        }
    }
}
