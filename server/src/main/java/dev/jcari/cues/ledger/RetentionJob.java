package dev.jcari.cues.ledger;

import dev.jcari.cues.config.CuesProperties;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes steps older than {@code CUES_RETENTION_DAYS} once a day. */
@Component
class RetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    private final LedgerService ledger;
    private final CuesProperties properties;
    private final Clock clock;

    RetentionJob(LedgerService ledger, CuesProperties properties, Clock clock) {
        this.ledger = ledger;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "0 15 3 * * *", zone = "UTC")
    void run() {
        int accounts = ledger.prune(clock.instant().minus(Duration.ofDays(properties.retentionDays())));
        if (accounts > 0) {
            log.info("Deleted steps older than {} days for {} accounts", properties.retentionDays(), accounts);
        }
    }
}
