package com.knowsphere.conversation;

import com.knowsphere.common.ApiException;
import com.knowsphere.common.ErrorHints;
import com.knowsphere.common.ExternalServiceException;
import com.knowsphere.common.RateLimiter;
import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.ConversationRepository.ConversationRow;
import com.knowsphere.persistence.DocumentRepository;
import com.knowsphere.persistence.DocumentRepository.DocumentRow;
import com.knowsphere.rag.AnswerService;
import com.knowsphere.rag.ChatAnswer;
import com.knowsphere.rag.ChatRequest;
import com.knowsphere.rag.EvidencePolicy;
import com.knowsphere.rag.HistoryTurn;
import com.knowsphere.rag.OverviewIntent;
import com.knowsphere.rag.QueryRewriter;
import com.knowsphere.rag.RetrievalRequest;
import com.knowsphere.rag.RetrievalService;
import com.knowsphere.rag.RetrievedChunk;
import com.knowsphere.security.AccessService;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** The question-answering flow: validate -> authorise -> rewrite -> retrieve -> gate -> generate -> validate -> persist. */
@Service
public class ChatService {
    public record ChatResult(UUID conversationId, UUID messageId, ChatAnswer answer, int latencyMs) {}

    private final AppProperties props;
    private final RateLimiter limiter;
    private final AccessService access;
    private final ConversationService conversations;
    private final QueryRewriter rewriter;
    private final RetrievalService retrieval;
    private final EvidencePolicy policy;
    private final AnswerService answers;
    private final DocumentRepository documents;

    public ChatService(AppProperties props, RateLimiter limiter, AccessService access, ConversationService conversations,
                       QueryRewriter rewriter, RetrievalService retrieval, EvidencePolicy policy, AnswerService answers,
                       DocumentRepository documents) {
        this.props = props;
        this.limiter = limiter;
        this.access = access;
        this.conversations = conversations;
        this.rewriter = rewriter;
        this.retrieval = retrieval;
        this.policy = policy;
        this.answers = answers;
        this.documents = documents;
    }

    public ChatResult ask(UUID userId, UUID spaceId, UUID conversationId, UUID documentId, String rawQuestion) {
        String question = TextAnalysis.normalize(rawQuestion);
        if (question.isBlank()) throw ApiException.badRequest("empty_question", "Please enter a question.");
        if (question.length() > props.rag().maxQuestionChars()) {
            throw ApiException.badRequest("question_too_long", "The question is too long (limit " + props.rag().maxQuestionChars() + " characters).");
        }
        limiter.check("chat:" + userId, props.rateLimit().chatPerMinute(), Duration.ofMinutes(1));
        access.requireMember(spaceId, userId);
        if (documentId != null) {
            // the chosen document must belong to the chosen space (membership above already covers that space)
            DocumentRow scoped = documents.findById(documentId).orElseThrow(ApiException::notFound);
            if (!scoped.spaceId().equals(spaceId)) throw ApiException.notFound();
        }

        ConversationRow conversation = null;
        List<HistoryTurn> history = List.of();
        if (conversationId != null) {
            conversation = conversations.requireOwned(conversationId, userId);
            if (!conversation.spaceId().equals(spaceId)) {
                throw ApiException.badRequest("space_mismatch", "This conversation belongs to a different knowledge space.");
            }
            history = conversations.history(conversationId, props.rag().historyTurns());
        }

        long start = System.nanoTime();
        ChatAnswer answer;
        try {
            boolean overview = OverviewIntent.matches(question);
            List<RetrievedChunk> ranked;
            if (overview) {
                ranked = retrieval.overview(userId, spaceId, documentId, 8);     // "summarise / what is this about": spread of passages
            } else {
                String query = rewriter.rewrite(question, history);
                ranked = retrieval.retrieve(new RetrievalRequest(userId, spaceId, query, props.rag().topK(), documentId));
            }
            if (ranked.isEmpty() || (!overview && !policy.isSufficient(ranked))) {
                answer = ChatAnswer.insufficient();           // weak evidence: do not even call the LLM
            } else {
                answer = answers.answer(new ChatRequest(userId, spaceId, conversationId, question, history), policy.select(ranked));
            }
        } catch (ExternalServiceException e) {
            throw ApiException.badGateway(ErrorHints.userMessage(e));
        }
        int latencyMs = (int) ((System.nanoTime() - start) / 1_000_000);
        ConversationService.SavedTurn saved = conversations.saveTurn(userId, spaceId, conversationId, question, answer, latencyMs);
        return new ChatResult(saved.conversationId(), saved.messageId(), answer, latencyMs);
    }
}
