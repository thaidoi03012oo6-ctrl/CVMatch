package com.recruitment.ai.tool;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RecruitmentMemoryTool {

    private static final Logger log = LoggerFactory.getLogger(RecruitmentMemoryTool.class);

    private final Map<String, Map<String, String>> sessionMemories = new ConcurrentHashMap<>();

    private final ThreadLocal<String> currentSessionId = ThreadLocal.withInitial(() -> "default-session");

    public void setCurrentSessionId(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            currentSessionId.set(sessionId.trim());
        } else {
            currentSessionId.set("default-session");
        }
    }

    public void clearCurrentSessionId() {
        currentSessionId.remove();
    }

    public Map<String, String> getMemoriesForSession(String sessionId) {
        String sid = (sessionId != null && !sessionId.isBlank()) ? sessionId : "default-session";
        return new LinkedHashMap<>(sessionMemories.getOrDefault(sid, Collections.emptyMap()));
    }

    public void clearMemoriesForSession(String sessionId) {
        String sid = (sessionId != null && !sessionId.isBlank()) ? sessionId : "default-session";
        sessionMemories.remove(sid);
    }

    @Tool("Ghi nhớ một thông tin quan trọng, sở thích hoặc yêu cầu cá nhân của người dùng (ví dụ: mức lương mong muốn, khu vực làm việc, chức danh quan tâm, kỹ năng sở trường...)")
    public String rememberUserFact(
            @P("Tên khóa/chủ đề của thông tin cần nhớ, vd: 'preferred_location', 'target_salary', 'desired_role', 'skills'") String key,
            @P("Chi tiết nội dung cần ghi nhớ") String value) {
        if (key == null || key.isBlank() || value == null || value.isBlank()) {
            return "Không thể ghi nhớ vì khóa hoặc nội dung rỗng.";
        }
        String sid = currentSessionId.get();
        sessionMemories.computeIfAbsent(sid, s -> new ConcurrentHashMap<>()).put(key.trim().toLowerCase(), value.trim());
        log.info("[MemoryTool] Saved for session {}: {} = {}", sid, key, value);
        return String.format("Đã ghi nhớ vào bộ nhớ: [%s] = '%s'", key.trim(), value.trim());
    }

    @Tool("Tra cứu lại thông tin đã ghi nhớ của người dùng theo từ khóa hoặc tên chủ đề")
    public String recallUserFact(
            @P("Khóa hoặc từ khóa cần tra cứu trong bộ nhớ") String query) {
        if (query == null || query.isBlank()) {
            return listAllMemories();
        }
        String sid = currentSessionId.get();
        Map<String, String> memories = sessionMemories.get(sid);
        if (memories == null || memories.isEmpty()) {
            return "Hiện tại chưa có thông tin nào được lưu trong bộ nhớ của người dùng này.";
        }

        String qLower = query.trim().toLowerCase();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : memories.entrySet()) {
            if (entry.getKey().contains(qLower) || entry.getValue().toLowerCase().contains(qLower)) {
                sb.append("• ").append(entry.getKey()).append(": ").append(entry.getValue()).append("\n");
            }
        }

        if (sb.length() == 0) {
            return "Không tìm thấy thông tin phù hợp với truy vấn '" + query + "' trong bộ nhớ. Hiện có: " + listAllMemories();
        }
        return "Thông tin tìm thấy trong bộ nhớ:\n" + sb.toString().trim();
    }

    @Tool("Xem toàn bộ danh sách các thông tin và sở thích đã được ghi nhớ của người dùng hiện tại")
    public String listAllMemories() {
        String sid = currentSessionId.get();
        Map<String, String> memories = sessionMemories.get(sid);
        if (memories == null || memories.isEmpty()) {
            return "Bộ nhớ hiện tại đang trống (chưa ghi nhớ thông tin nào).";
        }
        StringBuilder sb = new StringBuilder("Toàn bộ thông tin đang ghi nhớ:\n");
        for (Map.Entry<String, String> entry : memories.entrySet()) {
            sb.append("• ").append(entry.getKey()).append(": ").append(entry.getValue()).append("\n");
        }
        return sb.toString().trim();
    }

    @Tool("Quên hoặc xóa một thông tin đã ghi nhớ theo khóa")
    public String forgetUserFact(
            @P("Khóa thông tin cần xóa") String key) {
        if (key == null || key.isBlank()) return "Khóa không hợp lệ.";
        String sid = currentSessionId.get();
        Map<String, String> memories = sessionMemories.get(sid);
        if (memories != null && memories.remove(key.trim().toLowerCase()) != null) {
            return "Đã xóa thông tin '" + key.trim() + "' khỏi bộ nhớ.";
        }
        return "Không tìm thấy thông tin với khóa '" + key.trim() + "' để xóa.";
    }
}
