package com.knowsphere.rag;

import java.util.List;

public interface AnswerService {
    ChatAnswer answer(ChatRequest request, List<RetrievedChunk> evidence);
}
