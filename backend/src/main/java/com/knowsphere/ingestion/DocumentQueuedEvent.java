package com.knowsphere.ingestion;

import java.util.UUID;

public record DocumentQueuedEvent(UUID documentId) {}
