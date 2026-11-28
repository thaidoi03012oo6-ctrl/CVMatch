package com.recruitment.ai.service;

import com.recruitment.ai.dto.response.ChatHistoryResponse;
import com.recruitment.ai.repository.CvChunkRepository;
import com.recruitment.ai.tool.RecruitmentDatabaseTool;
import com.recruitment.ai.tool.RecruitmentMemoryTool;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class ChatbotService {

    private static final Logger log = LoggerFactory.getLogger(ChatbotService.class);

    private final EmbeddingHelperService embeddingHelper;
    private final CvChunkRepository cvChunkRepository;
    private final ChatLanguageModel geminiChatModel;
    private final RecruitmentAssistant recruitmentAssistant;
    private final RecruitmentMemoryTool memoryTool;
    private final RecruitmentDatabaseTool databaseTool;
    private final ChatMemoryProvider chatMemoryProvider;

    public ChatbotService(
            EmbeddingHelperService embeddingHelper,
            CvChunkRepository cvChunkRepository,
            ChatLanguageModel geminiChatModel,
            RecruitmentAssistant recruitmentAssistant,
            RecruitmentMemoryTool memoryTool,
            RecruitmentDatabaseTool databaseTool,
            ChatMemoryProvider chatMemoryProvider) {
        this.embeddingHelper = embeddingHelper;
        this.cvChunkRepository = cvChunkRepository;
        this.geminiChatModel = geminiChatModel;
        this.recruitmentAssistant = recruitmentAssistant;
        this.memoryTool = memoryTool;
        this.databaseTool = databaseTool;
        this.chatMemoryProvider = chatMemoryProvider;
    }

    private String generateWithRetry(String prompt, int maxRetries) {
        Exception lastError = null;
        for (int i = 1; i <= maxRetries; i++) {
            try {
                return geminiChatModel.generate(prompt);
            } catch (Exception e) {
                lastError = e;
                log.warn("Gemini Chatbot call failed (attempt {}/{}): {}", i, maxRetries, e.getMessage());
                if (i < maxRetries) {
                    try {
                        Thread.sleep(1200L * i);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        throw new RuntimeException("Gemini Chatbot failed: " + (lastError != null ? lastError.getMessage() : "unknown"), lastError);
    }

    private String cleanBotMarkdownHeadings(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String[] lines = text.replace("\r\n", "\n").split("\n", -1);
        StringBuilder sb = new StringBuilder(text.length());
        for (String rawLine : lines) {
            String trimmed = rawLine.trim();
            if (trimmed.matches("^#{1,6}$")) {
                continue;
            }
            String line = rawLine;
            if (trimmed.matches("^\\*\\*\\s*(?:#{2,6}\\s*|#\\s+).+\\*\\*$")) {
                line = trimmed.replaceFirst("^\\*\\*\\s*(?:#{2,6}\\s*|#\\s+)", "**");
            } else if (trimmed.matches("^(?:#{2,6}\\s*|#\\s+).+")) {
                String content = trimmed.replaceFirst("^(?:#{2,6}\\s*|#\\s+)", "")
                        .replaceFirst("\\s+#+$", "")
                        .trim();
                line = (content.startsWith("**") && content.endsWith("**"))
                        ? content
                        : "**" + content + "**";
            } else {
                line = rawLine.replaceFirst("^(\\s*(?:[-•*]|\\d+\\.)\\s+)(?:#{2,6}\\s*|#\\s+)", "$1");
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line);
        }
        return sb.toString();
    }

    public String askAssistant(String userQuestion) {
        return askAssistant(userQuestion, "default-session", null, null, null, null);
    }

    public String askAssistant(String userQuestion, String sessionId) {
        return askAssistant(userQuestion, sessionId, null, null, null, null);
    }

    public String askAssistant(String userQuestion, String sessionId, String userId, String role, String activeCvId, String activeJdId) {
        String sid = (sessionId != null && !sessionId.isBlank()) ? sessionId.trim() : "default-session";
        log.info("Chatbot query [session: {}, user: {}, activeCv: {}, activeJd: {}]: {}",
                sid, userId, activeCvId, activeJdId, userQuestion);

        memoryTool.setCurrentSessionId(sid);
        databaseTool.setActiveContext(userId, role, activeCvId, activeJdId);

        try {
            String response = recruitmentAssistant.chat(sid, userQuestion);
            if (response != null && !response.isBlank()) {
                return cleanBotMarkdownHeadings(response);
            }
        } catch (Exception e) {
            log.warn("LangChain4j AiServices failed, falling back to RAG retry: {}", e.getMessage());
        } finally {
            memoryTool.clearCurrentSessionId();
            databaseTool.clearActiveContext();
        }

        return fallbackRag(userQuestion, userId, role, activeCvId, activeJdId);
    }

    private String fallbackRag(String userQuestion, String userId, String role, String activeCvId, String activeJdId) {
        databaseTool.setActiveContext(userId, role, activeCvId, activeJdId);
        try {
            StringBuilder contextBuilder = new StringBuilder();

            if ((activeCvId != null && !activeCvId.isBlank()) || (activeJdId != null && !activeJdId.isBlank())) {
                try {
                    contextBuilder.append(databaseTool.getActiveSelectionDetails()).append("\n\n");
                    contextBuilder.append(databaseTool.findMatchesForActiveSelection()).append("\n\n");
                } catch (Exception e) {
                    log.debug("Fallback active selection failed: {}", e.getMessage());
                }
            }

            try {
                contextBuilder.append(databaseTool.searchOpenJobs(userQuestion, "")).append("\n\n");
            } catch (Exception e) {
                log.debug("Fallback jobs failed: {}", e.getMessage());
            }

            try {
                String questionVector = embeddingHelper.embedToPgVectorString(userQuestion);
                List<Object[]> relevantRows = cvChunkRepository.findTopRelevantCvChunks(questionVector, 4);
                for (Object[] row : relevantRows) {
                    String title = (String) row[1];
                    String chunkContent = (String) row[2];
                    double similarity = ((Number) row[3]).doubleValue();

                    contextBuilder.append("--- TÀI LIỆU: ").append(title).append(" (Độ tương đồng: ")
                            .append(String.format("%.2f", similarity)).append(") ---\n")
                            .append(chunkContent).append("\n\n");
                }
            } catch (Exception e) {
                log.debug("Fallback CV chunks skipped: {}", e.getMessage());
            }

            String ragPrompt = String.format("""
                Bạn là Trợ lý AI Tuyển dụng thông minh của Hệ thống SmartRecruit AI.
                HƯỚNG DẪN TRẢ LỜI:
                - Dựa vào ngữ cảnh hồ sơ đang chọn chính (CV/JD chính) và dữ liệu thực tế từ hệ thống bên dưới để trả lời chính xác.
                - Trả lời bằng tiếng Việt lịch sự, súc tích, chuyên nghiệp, có xuống dòng, gạch đầu dòng và icon phù hợp.
                - Trình bày tự nhiên bằng gạch đầu dòng (- ) và in đậm (**...**), TUYỆT ĐỐI KHÔNG dùng dấu # để tạo tiêu đề Markdown (#, ##, ###).

                [NGỮ CẢNH HỆ THỐNG]:
                %s

                [CÂU HỎI CỦA NGƯỜI DÙNG]:
                %s
                """,
                    contextBuilder.length() > 0 ? contextBuilder.toString() : "Chưa có tài liệu cụ thể phù hợp.",
                    userQuestion
            );

            return cleanBotMarkdownHeadings(generateWithRetry(ragPrompt, 2));
        } catch (Exception ex) {
            log.error("Lỗi fallback Chatbot: {}", ex.getMessage());
            return "Xin lỗi, hiện tại dịch vụ AI đang tạm thời gián đoạn (" + ex.getMessage() + "). Vui lòng thử lại sau giây lát!";
        } finally {
            databaseTool.clearActiveContext();
        }
    }

    public Map<String, String> getSessionMemories(String sessionId) {
        String sid = (sessionId != null && !sessionId.isBlank()) ? sessionId.trim() : "default-session";
        return memoryTool.getMemoriesForSession(sid);
    }

    public void clearMemory(String sessionId) {
        String sid = (sessionId != null && !sessionId.isBlank()) ? sessionId.trim() : "default-session";
        memoryTool.clearMemoriesForSession(sid);
        ChatMemory chatMemory = chatMemoryProvider.get(sid);
        if (chatMemory != null) {
            chatMemory.clear();
        }
        log.info("Cleared memory for session {}", sid);
    }

    public List<ChatHistoryResponse> getChatHistory(String sessionId) {
        String sid = (sessionId != null && !sessionId.isBlank()) ? sessionId.trim() : "default-session";
        ChatMemory chatMemory = chatMemoryProvider.get(sid);
        if (chatMemory == null) {
            return Collections.emptyList();
        }
        List<ChatHistoryResponse> history = new ArrayList<>();
        for (ChatMessage msg : chatMemory.messages()) {
            if (msg instanceof UserMessage um) {
                history.add(new ChatHistoryResponse("user", um.singleText()));
            } else if (msg instanceof AiMessage am) {
                if (am.text() != null && !am.text().isBlank()) {
                    history.add(new ChatHistoryResponse("assistant", am.text()));
                }
            }
        }
        return history;
    }

    public Map<String, Object> checkHealth() {
        Map<String, Object> health = new HashMap<>();
        long start = System.currentTimeMillis();
        try {
            String embedVector = embeddingHelper.embedToPgVectorString("health check ping");
            String chatReply = generateWithRetry("Trả lời đúng 1 chữ: OK", 2);
            long latency = System.currentTimeMillis() - start;
            health.put("status", "CONNECTED");
            health.put("latencyMs", latency);
            health.put("message", "Kết nối Gemini AI hoạt động bình thường.");
            health.put("reply", chatReply.trim());
            health.put("vectorDimensions", embedVector.split(",").length);
            health.put("toolsEnabled", List.of("RecruitmentMemoryTool", "RecruitmentDatabaseTool"));
            health.put("chatMemoryEnabled", true);
        } catch (Exception e) {
            health.put("status", "DISCONNECTED");
            health.put("error", e.getMessage());
        }
        return health;
    }
}
