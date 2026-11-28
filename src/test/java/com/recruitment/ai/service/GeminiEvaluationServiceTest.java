package com.recruitment.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeminiEvaluationServiceTest {
    @Test
    void malformedModelResponseProducesNoScoreInsteadOfInventingOne() {
        ChatLanguageModel model = mock(ChatLanguageModel.class);
        when(model.generate(anyString())).thenReturn("{\"matchScore\":null}");
        GeminiEvaluationService service = new GeminiEvaluationService(model, new ObjectMapper());

        GeminiEvaluationService.EvaluationResult result = service.evaluateMatch("Engineer", "Requirements", "CV", "Experience");

        assertThat(result.matchScore()).isNull();
        assertThat(result.detailedReason()).contains("Chưa đủ dữ liệu");
    }
}
