package com.knowsphere.rag;

import com.knowsphere.common.TextAnalysis;
import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.ChunkRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Vector search + keyword search, fused with RRF, then reranked. Access filtering happens inside the SQL. */
@Service
public class HybridRetrievalService implements RetrievalService {
    private final EmbeddingGateway embeddings;
    private final ChunkRepository chunks;
    private final Reranker reranker;
    private final AppProperties props;

    public HybridRetrievalService(EmbeddingGateway embeddings, ChunkRepository chunks, Reranker reranker, AppProperties props) {
        this.embeddings = embeddings;
        this.chunks = chunks;
        this.reranker = reranker;
        this.props = props;
    }

    @Override
    public List<RetrievedChunk> overview(UUID userId, UUID spaceId, UUID documentId, int limit) {
        return chunks.sampleForOverview(userId, spaceId, documentId, 3, limit).stream().map(c -> c.withScore(1.0)).toList();
    }

    @Override
    public List<RetrievedChunk> retrieve(RetrievalRequest request) {
        float[] queryVector = embeddings.embedQuery(request.query());
        int pool = Math.max(request.topK(), props.rag().candidatePool());
        List<RetrievedChunk> vector = chunks.searchVector(request.userId(), request.spaceId(), request.documentId(), queryVector, pool);
        List<String> words = TextAnalysis.searchWords(request.query(), 12);
        List<RetrievedChunk> keyword = words.isEmpty() ? List.of()
                : chunks.searchKeyword(request.userId(), request.spaceId(), request.documentId(), String.join(" | ", words), queryVector, pool);
        List<RetrievedChunk> fused = RankFusion.fuse(List.of(vector, keyword), 60);
        List<RetrievedChunk> reranked = reranker.rerank(request.query(), fused.subList(0, Math.min(pool, fused.size())));
        return reranked.subList(0, Math.min(request.topK(), reranked.size()));
    }
}
