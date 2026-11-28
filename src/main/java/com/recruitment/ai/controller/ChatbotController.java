package com.recruitment.ai.controller;

import com.recruitment.ai.dto.request.ChatRequest;
import com.recruitment.ai.dto.response.ChatHistoryResponse;
import com.recruitment.ai.dto.response.ChatResponse;
import com.recruitment.ai.service.ChatbotService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/chatbot")
public class ChatbotController {

    private final ChatbotService chatbotService;

    public ChatbotController(ChatbotService chatbotService) {
        this.chatbotService = chatbotService;
    }

    private String resolveSessionId(String sessionId, Authentication auth) {
        if (sessionId != null && !sessionId.isBlank()) {
            return sessionId.trim();
        }
        if (auth != null && auth.getName() != null && !auth.getName().isBlank()) {
            return "user-" + auth.getName().trim();
        }
        return "default-session";
    }

    @PostMapping("/ask")
    public ResponseEntity<ChatResponse> askAssistant(
            @Valid @RequestBody ChatRequest request,
            Authentication auth) {
        String sid = resolveSessionId(request.getSessionId(), auth);
        String userId = (auth != null && auth.getName() != null && !auth.getName().isBlank()) ? auth.getName().trim() : null;
        String role = (auth != null && auth.getAuthorities() != null && !auth.getAuthorities().isEmpty())
                ? auth.getAuthorities().iterator().next().getAuthority()
                : null;
        String answer = chatbotService.askAssistant(
                request.getQuestion(),
                sid,
                userId,
                role,
                request.getActiveCvId(),
                request.getActiveJdId()
        );
        Map<String, String> memories = chatbotService.getSessionMemories(sid);
        return ResponseEntity.ok(new ChatResponse(answer, sid, memories));
    }

    @GetMapping("/memory")
    public ResponseEntity<Map<String, Object>> getMemory(
            @RequestParam(required = false) String sessionId,
            Authentication auth) {
        String sid = resolveSessionId(sessionId, auth);
        Map<String, String> memories = chatbotService.getSessionMemories(sid);
        List<ChatHistoryResponse> history = chatbotService.getChatHistory(sid);
        return ResponseEntity.ok(Map.of(
                "sessionId", sid,
                "memories", memories,
                "historyCount", history.size(),
                "history", history
        ));
    }

    @DeleteMapping("/memory")
    public ResponseEntity<Map<String, Object>> clearMemory(
            @RequestParam(required = false) String sessionId,
            Authentication auth) {
        String sid = resolveSessionId(sessionId, auth);
        chatbotService.clearMemory(sid);
        return ResponseEntity.ok(Map.of(
                "message", "Đã xóa toàn bộ bộ nhớ hội thoại và thông tin lưu trữ của session thành công",
                "sessionId", sid
        ));
    }

    @GetMapping("/history")
    public ResponseEntity<List<ChatHistoryResponse>> getHistory(
            @RequestParam(required = false) String sessionId,
            Authentication auth) {
        String sid = resolveSessionId(sessionId, auth);
        return ResponseEntity.ok(chatbotService.getChatHistory(sid));
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> getGeminiHealth() {
        return ResponseEntity.ok(chatbotService.checkHealth());
    }
}
