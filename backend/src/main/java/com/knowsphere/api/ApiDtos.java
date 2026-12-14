package com.knowsphere.api;

import com.knowsphere.rag.Citation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** HTTP contracts. Records are mapped explicitly from persistence rows: internal ids, hashes and paths never appear here. */
public final class ApiDtos {
    private ApiDtos() {}

    // ---- auth ----
    public record RegisterRequest(@NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Size(max = 80) String displayName,
                                  @NotBlank @Size(min = 10, max = 72) String password) {}
    public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {}
    public record UserProfile(UUID id, String email, String displayName, String role) {}
    public record AuthResponse(String token, long expiresInSeconds, UserProfile user) {}

    // ---- spaces ----
    public record SpaceDto(UUID id, String name, String role, int documentCount) {}
    public record CreateSpaceRequest(@NotBlank @Size(max = 120) String name) {}
    public record AddMemberRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record MemberDto(UUID userId, String displayName, String email, String role) {}

    // ---- documents ----
    public record DocumentDto(UUID id, UUID spaceId, String name, String status, String errorMessage, long sizeBytes,
                              Integer pageCount, int chunkCount, Instant createdAt, boolean canManage) {}
    public record SourceDto(UUID chunkId, UUID documentId, String documentName, Integer page, String section, String content) {}

    // ---- chat ----
    public record ChatRequestDto(UUID conversationId, @NotNull UUID spaceId, UUID documentId, @NotBlank @Size(max = 4000) String question) {}
    public record ChatResponseDto(UUID conversationId, UUID messageId, String answer, List<Citation> citations,
                                  String status, int latencyMs) {}
    public record ConversationDto(UUID id, UUID spaceId, String title, Instant updatedAt) {}
    public record MessageDto(UUID id, String role, String content, String status, List<Citation> citations, Instant createdAt) {}
    public record ConversationDetailDto(UUID id, UUID spaceId, String title, List<MessageDto> messages) {}

    // ---- support ----
    public record ContactRequest(@NotBlank @Size(max = 80) String name,
                                 @NotBlank @Email @Size(max = 254) String email,
                                 @NotBlank @Size(max = 150) String subject,
                                 @NotBlank @Size(min = 10, max = 4000) String message) {}
    public record SupportMessageDto(UUID id, String name, String email, String subject, String message, String status, Instant createdAt) {}

    // ---- evaluation ----
    public record EvalQuestionDto(@NotBlank @Size(max = 500) String question, @Size(max = 255) String expectedDocument,
                                  @Size(max = 10) List<@Size(max = 100) String> expectedKeywords, Boolean answerable) {}
    public record EvalRequestDto(@NotNull UUID spaceId, @Min(1) @Max(20) Integer k, Boolean generateAnswers,
                                 @NotEmpty @Size(max = 100) List<@Valid EvalQuestionDto> questions) {}
}
