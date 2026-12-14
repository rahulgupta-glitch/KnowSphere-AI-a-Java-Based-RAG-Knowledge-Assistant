package com.knowsphere.ingestion;

import com.knowsphere.persistence.DocumentRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Self-healing: re-queues work lost to a restart or a full queue, and fails jobs that never finish. */
@Component
public class IngestionRecovery {
    private static final Logger log = LoggerFactory.getLogger(IngestionRecovery.class);
    private final DocumentRepository documents;
    private final ApplicationEventPublisher events;

    public IngestionRecovery(DocumentRepository documents, ApplicationEventPublisher events) {
        this.documents = documents;
        this.events = events;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        int reset = documents.resetProcessingToPending();
        if (reset > 0) log.info("Re-queued {} documents interrupted by a restart", reset);
        documents.findAllPending().forEach(this::publish);
    }

    @Scheduled(fixedDelay = 120_000, initialDelay = 120_000)
    public void sweep() {
        documents.failStaleProcessing(30 * 60);
        documents.findStalePending(90).forEach(this::publish);
    }

    private void publish(UUID id) {
        try {
            events.publishEvent(new DocumentQueuedEvent(id));
        } catch (TaskRejectedException e) {
            log.warn("Ingestion queue full; document {} will be retried", id);
        }
    }
}
