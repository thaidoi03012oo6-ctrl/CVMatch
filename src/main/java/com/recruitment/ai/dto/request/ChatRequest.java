package com.recruitment.ai.dto.request;

import jakarta.validation.constraints.NotBlank;

public class ChatRequest {
    @NotBlank
    private String question;
    private String sessionId;
    private String activeCvId;
    private String activeJdId;

    public ChatRequest() {}

    public ChatRequest(String question) {
        this.question = question;
    }

    public ChatRequest(String question, String sessionId) {
        this.question = question;
        this.sessionId = sessionId;
    }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }

    public String getActiveCvId() { return activeCvId; }
    public void setActiveCvId(String activeCvId) { this.activeCvId = activeCvId; }

    public String getActiveJdId() { return activeJdId; }
    public void setActiveJdId(String activeJdId) { this.activeJdId = activeJdId; }
}
