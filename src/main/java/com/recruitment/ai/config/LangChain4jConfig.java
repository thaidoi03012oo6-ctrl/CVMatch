package com.recruitment.ai.config;

import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.googleai.GoogleAiEmbeddingModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class LangChain4jConfig {

    @Value("${gemini.api.key:${GEMINI_API_KEY:}}")
    private String apiKey;

    @Value("${gemini.api.model:gemini-3.5-flash}")
    private String chatModelName;

    @Value("${gemini.embedding.model:gemini-embedding-001}")
    private String embeddingModelName;

    @Value("${gemini.embedding.dimension:768}")
    private int embeddingDimension;

    @Bean
    public ChatLanguageModel geminiChatModel() {
        return GoogleAiGeminiChatModel.builder()
                .apiKey(apiKey)
                .modelName(chatModelName)
                .temperature(0.2)
                .timeout(Duration.ofSeconds(60))
                .logRequestsAndResponses(false)
                .build();
    }

    @Bean
    public EmbeddingModel geminiEmbeddingModel() {
        return GoogleAiEmbeddingModel.builder()
                .apiKey(apiKey)
                .modelName(embeddingModelName)
                .outputDimensionality(embeddingDimension)
                .timeout(Duration.ofSeconds(60))
                .build();
    }

    @Bean
    public DocumentSplitter documentSplitter() {
        return DocumentSplitters.recursive(500, 100);
    }

    @Bean
    public dev.langchain4j.memory.chat.ChatMemoryProvider chatMemoryProvider() {
        java.util.Map<Object, dev.langchain4j.memory.ChatMemory> memories = new java.util.concurrent.ConcurrentHashMap<>();
        return memoryId -> memories.computeIfAbsent(memoryId, id ->
                dev.langchain4j.memory.chat.MessageWindowChatMemory.builder()
                        .id(id)
                        .maxMessages(25)
                        .build()
        );
    }

    @Bean
    public com.recruitment.ai.service.RecruitmentAssistant recruitmentAssistant(
            ChatLanguageModel geminiChatModel,
            dev.langchain4j.memory.chat.ChatMemoryProvider chatMemoryProvider,
            com.recruitment.ai.tool.RecruitmentMemoryTool memoryTool,
            com.recruitment.ai.tool.RecruitmentDatabaseTool databaseTool) {
        return dev.langchain4j.service.AiServices.builder(com.recruitment.ai.service.RecruitmentAssistant.class)
                .chatLanguageModel(geminiChatModel)
                .chatMemoryProvider(chatMemoryProvider)
                .tools(memoryTool, databaseTool)
                .build();
    }
}
