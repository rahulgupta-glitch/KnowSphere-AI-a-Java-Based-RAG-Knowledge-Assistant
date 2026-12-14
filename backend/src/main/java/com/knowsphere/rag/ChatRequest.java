package com.knowsphere.rag;

import java.util.List;
import java.util.UUID;

/** Internal request passed to the answer service (not the HTTP DTO). */
public record ChatRequest(UUID userId, UUID spaceId, UUID conversationId, String question, List<HistoryTurn> history) {}
