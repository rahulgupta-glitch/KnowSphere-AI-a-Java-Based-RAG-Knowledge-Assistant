package com.knowsphere.conversation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowsphere.common.ApiException;
import com.knowsphere.common.TextAnalysis;
import com.knowsphere.persistence.ConversationRepository;
import com.knowsphere.persistence.ConversationRepository.ConversationRow;
import com.knowsphere.persistence.ConversationRepository.MessageRow;
import com.knowsphere.rag.ChatAnswer;
import com.knowsphere.rag.Citation;
import com.knowsphere.rag.HistoryTurn;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {
    public record SavedTurn(UUID conversationId, UUID messageId) {}

    private final ConversationRepository repo;
    private final ObjectMapper mapper;

    public ConversationService(ConversationRepository repo, ObjectMapper mapper) {
        this.repo = repo;
        this.mapper = mapper;
    }

    public ConversationRow requireOwned(UUID conversationId, UUID userId) {
        return repo.findOwned(conversationId, userId).orElseThrow(ApiException::notFound);
    }

    public List<HistoryTurn> history(UUID conversationId, int turns) {
        return repo.recentMessages(conversationId, Math.max(2, turns * 2)).stream()
                .map(m -> new HistoryTurn(m.role(), m.content())).toList();
    }

    /** Persists the question and the answer together (all-or-nothing) and returns the conversation/message ids. */
    @Transactional
    public SavedTurn saveTurn(UUID userId, UUID spaceId, UUID conversationId, String question, ChatAnswer answer, int latencyMs) {
        UUID convId = conversationId != null ? conversationId
                : repo.create(userId, spaceId, TextAnalysis.truncate(question.replaceAll("\\s+", " "), 60));
        repo.insertMessage(convId, "USER", question, null, "[]", null, null, null);
        String citations;
        try {
            citations = mapper.writeValueAsString(answer.citations());
        } catch (JsonProcessingException e) {
            citations = "[]";
        }
        UUID messageId = repo.insertMessage(convId, "ASSISTANT", answer.text(), answer.status(), citations,
                answer.promptTokens(), answer.completionTokens(), latencyMs);
        repo.touch(convId);
        return new SavedTurn(convId, messageId);
    }

    public List<ConversationRow> list(UUID userId) { return repo.listForUser(userId, 50); }

    public List<MessageRow> messages(UUID conversationId, UUID userId) {
        requireOwned(conversationId, userId);
        return repo.listMessages(conversationId);
    }

    public void delete(UUID conversationId, UUID userId) {
        if (!repo.deleteOwned(conversationId, userId)) throw ApiException.notFound();
    }

    public List<Citation> parseCitations(String json) {
        try {
            return json == null ? List.of() : mapper.readValue(json, new TypeReference<List<Citation>>() {});
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }
}
