package com.knowsphere.api;

import com.knowsphere.api.ApiDtos.*;
import com.knowsphere.conversation.ChatService;
import com.knowsphere.conversation.ConversationService;
import com.knowsphere.persistence.ConversationRepository.ConversationRow;
import com.knowsphere.security.AuthContext;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ChatController {
    private final ChatService chat;
    private final ConversationService conversations;
    private final AuthContext context;

    public ChatController(ChatService chat, ConversationService conversations, AuthContext context) {
        this.chat = chat;
        this.conversations = conversations;
        this.context = context;
    }

    @PostMapping("/chat")
    public ChatResponseDto ask(@Valid @RequestBody ChatRequestDto r) {
        ChatService.ChatResult res = chat.ask(context.userId(), r.spaceId(), r.conversationId(), r.documentId(), r.question());
        return new ChatResponseDto(res.conversationId(), res.messageId(), res.answer().text(), res.answer().citations(),
                res.answer().status(), res.latencyMs());
    }

    @GetMapping("/conversations")
    public List<ConversationDto> list() {
        return conversations.list(context.userId()).stream()
                .map(c -> new ConversationDto(c.id(), c.spaceId(), c.title(), c.updatedAt())).toList();
    }

    @GetMapping("/conversations/{id}")
    public ConversationDetailDto get(@PathVariable UUID id) {
        UUID user = context.userId();
        ConversationRow c = conversations.requireOwned(id, user);
        List<MessageDto> messages = conversations.messages(id, user).stream()
                .map(m -> new MessageDto(m.id(), m.role(), m.content(), m.status(), conversations.parseCitations(m.citationsJson()), m.createdAt()))
                .toList();
        return new ConversationDetailDto(c.id(), c.spaceId(), c.title(), messages);
    }

    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        conversations.delete(id, context.userId());
        return ResponseEntity.noContent().build();
    }
}
