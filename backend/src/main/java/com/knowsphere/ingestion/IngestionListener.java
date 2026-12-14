package com.knowsphere.ingestion;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Starts background processing only after the upload transaction has committed. */
@Component
public class IngestionListener {
    private final IngestionOrchestrator orchestrator;

    public IngestionListener(IngestionOrchestrator orchestrator) { this.orchestrator = orchestrator; }

    @Async("ingestionExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onQueued(DocumentQueuedEvent event) {
        orchestrator.process(event.documentId());
    }
}
