package com.recruitment.ai.dto.response;

import java.util.Map;

public class ChatResponse {
    private String answer;
    private String sessionId;
    private Map<String, String> memories;

    public ChatResponse() {}

    public ChatResponse(String answer) {
        this.answer = answer;
    }

    public ChatResponse(String answer, String sessionId, Map<String, String> memories) {
        this.answer = answer;
        this.sessionId = sessionId;
        this.memories = memories;
    }

    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }

    public Map<String, String> getMemories() { return memories; }
    public void setMemories(Map<String, String> memories) { this.memories = memories; }
}
