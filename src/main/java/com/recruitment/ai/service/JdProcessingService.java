package com.recruitment.ai.service;

import com.recruitment.ai.dto.response.JdSearchResultDto;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.JdChunk;
import com.recruitment.ai.entity.Recruitment;
import com.recruitment.ai.dto.request.CreateJdRequest;
import com.recruitment.ai.repository.JdChunkRepository;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.service.LlmPdfExtractionService.ExtractedJdData;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.segment.TextSegment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class JdProcessingService {

    private static final Logger log = LoggerFactory.getLogger(JdProcessingService.class);

    private final FileStorageService fileStorageService;
    private final PdfExtractionService pdfExtractionService;
    private final LlmPdfExtractionService llmPdfExtractionService;
    private final DocumentSplitter documentSplitter;
    private final EmbeddingHelperService embeddingHelper;
    private final JdRepository jdRepository;
    private final JdChunkRepository jdChunkRepository;

    public JdProcessingService(
            FileStorageService fileStorageService,
            PdfExtractionService pdfExtractionService,
            LlmPdfExtractionService llmPdfExtractionService,
            DocumentSplitter documentSplitter,
            EmbeddingHelperService embeddingHelper,
            JdRepository jdRepository,
            JdChunkRepository jdChunkRepository) {
        this.fileStorageService = fileStorageService;
        this.pdfExtractionService = pdfExtractionService;
        this.llmPdfExtractionService = llmPdfExtractionService;
        this.documentSplitter = documentSplitter;
        this.embeddingHelper = embeddingHelper;
        this.jdRepository = jdRepository;
        this.jdChunkRepository = jdChunkRepository;
    }

    @Transactional
    public Jd processAndSaveJdFromSinglePdf(MultipartFile file, Recruitment recruitment) {
        log.info("Xử lý file PDF JD: {} cho nhà tuyển dụng: {}", file.getOriginalFilename(), recruitment.getCompanyName());

        String storedFilePath = fileStorageService.storeFile(file, "jds");
        String extractedText = pdfExtractionService.extractTextFromPdf(storedFilePath);

        ExtractedJdData extractedData = llmPdfExtractionService.extractJdFieldsWithLlm(extractedText);

        String summaryText = extractedData.jobTitle() + " " + extractedData.experience() + "\n" +
                (extractedText.length() > 2000 ? extractedText.substring(0, 2000) : extractedText);
        String jdVector = embeddingHelper.embedToPgVectorString(summaryText);

        Jd jd = new Jd();
        jd.setRecruitment(recruitment);
        jd.setJobTitle(extractedData.jobTitle());
        jd.setDescription(extractedData.description());
        jd.setStatus("OPEN");
        jd.setDeadline(extractedData.deadline());
        jd.setMinSalary(extractedData.minSalary());
        jd.setMaxSalary(extractedData.maxSalary());
        jd.setExperience(extractedData.experience());
        jd.setKhuVuc(extractedData.khuVuc());
        jd.setDomain(extractedData.domain());
        jd.setRawText(extractedText);
        jd.setVector(jdVector);
        jd.setMetaData(String.format("{\"filename\":\"%s\",\"company\":\"%s\"}",
                file.getOriginalFilename(), recruitment.getCompanyName()));
        jd.setCreatedAt(Instant.now());

        Jd savedJd = jdRepository.save(jd);

        Document doc = Document.from(extractedText);
        List<TextSegment> segments = documentSplitter.split(doc);

        List<JdChunk> chunkEntities = new ArrayList<>();
        for (int i = 0; i < segments.size(); i++) {
            TextSegment segment = segments.get(i);
            String chunkVector = embeddingHelper.embedToPgVectorString(segment.text());

            JdChunk chunk = new JdChunk();
            chunk.setJd(savedJd);
            chunk.setChunkIndex(i);
            chunk.setContent(segment.text());
            chunk.setVector(chunkVector);
            chunk.setMetaData(String.format("{\"index\":%d,\"length\":%d}", i, segment.text().length()));
            chunkEntities.add(chunk);
        }

        jdChunkRepository.saveAll(chunkEntities);
        log.info("Đã lưu JD [{}] cùng {} chunks.", savedJd.getJdId(), chunkEntities.size());

        return savedJd;
    }

    @Transactional
    public Jd processAndSaveJdFromForm(CreateJdRequest request, Recruitment recruitment) {
        String description = request.getDescription() == null ? "" : request.getDescription().trim();
        if (description.length() < 30 || description.length() > 30000) {
            throw new IllegalArgumentException("Mô tả JD phải từ 30 đến 30.000 ký tự.");
        }
        if (request.getJobTitle() == null || request.getJobTitle().isBlank()) {
            throw new IllegalArgumentException("Chức danh tuyển dụng không được để trống.");
        }
        if (request.getMinSalary() != null && request.getMaxSalary() != null
                && request.getMinSalary().compareTo(request.getMaxSalary()) > 0) {
            throw new IllegalArgumentException("Lương tối thiểu không thể cao hơn lương tối đa.");
        }
        String title = request.getJobTitle().trim();
        String summary = title + " " + (request.getExperience() == null ? "" : request.getExperience()) + "\n" + description;
        Jd jd = new Jd();
        jd.setRecruitment(recruitment);
        jd.setJobTitle(title);
        jd.setDescription(description);
        jd.setStatus("OPEN");
        jd.setDeadline(request.getDeadline());
        jd.setMinSalary(request.getMinSalary());
        jd.setMaxSalary(request.getMaxSalary());
        jd.setExperience(request.getExperience());
        jd.setSeniority(request.getSeniority());
        jd.setWorkType(request.getWorkType());
        jd.setWorkSchedule(request.getWorkSchedule());
        jd.setKhuVuc(request.getKhuVuc());
        jd.setDomain(request.getDomain());
        jd.setRawText(description);
        jd.setVector(embeddingHelper.embedToPgVectorString(summary));
        jd.setMetaData("{\"source\":\"manual-input\"}");
        jd.setCreatedAt(Instant.now());
        Jd savedJd = jdRepository.save(jd);

        List<TextSegment> segments = documentSplitter.split(Document.from(description));
        List<JdChunk> chunks = new ArrayList<>();
        for (int i = 0; i < segments.size(); i++) {
            TextSegment segment = segments.get(i);
            JdChunk chunk = new JdChunk();
            chunk.setJd(savedJd);
            chunk.setChunkIndex(i);
            chunk.setContent(segment.text());
            chunk.setVector(embeddingHelper.embedToPgVectorString(segment.text()));
            chunk.setMetaData(String.format("{\"index\":%d,\"length\":%d}", i, segment.text().length()));
            chunks.add(chunk);
        }
        jdChunkRepository.saveAll(chunks);
        return savedJd;
    }

    public List<JdSearchResultDto> searchJds(String keyword, String domain, String khuVuc, int topK) {
        return searchJds(keyword, domain, khuVuc, null, null, topK, 0);
    }

    public List<JdSearchResultDto> searchJds(String keyword, String domain, String khuVuc,
                                             BigDecimal minSalary, BigDecimal maxSalary, int topK, int offset) {
        return searchJds(keyword, domain, khuVuc, null, minSalary, maxSalary, topK, offset);
    }

    public List<JdSearchResultDto> searchJds(String keyword, String domain, String khuVuc, String companyIndustry,
                                             BigDecimal minSalary, BigDecimal maxSalary, int topK, int offset) {
        return searchJds(keyword, domain, khuVuc, companyIndustry, null, null, null, null, null,
                minSalary, maxSalary, topK, offset);
    }

    public List<JdSearchResultDto> searchJds(String keyword, String domain, String khuVuc, String companyIndustry,
                                             String experience, String seniority, String workType, String workSchedule,
                                             java.time.LocalDate postedAfter, BigDecimal minSalary, BigDecimal maxSalary,
                                             int topK, int offset) {
        String queryVector = null;
        String searchTerms = String.join("|", SearchSynonyms.expand(keyword));
        if (keyword != null && !keyword.isBlank()) {
            try { queryVector = embeddingHelper.embedToPgVectorString(searchTerms); }
            catch (Exception e) { log.warn("JD search continues with text filters because embeddings are unavailable: {}", e.getMessage()); }
        }
        List<Object[]> rows = jdRepository.searchJds(queryVector, searchTerms, domain, khuVuc, companyIndustry,
                experience, seniority, workType, workSchedule, postedAfter, minSalary, maxSalary,
                Math.max(1, Math.min(topK, 50)), Math.max(0, offset));
        List<JdSearchResultDto> dtos = new ArrayList<>();
        for (Object[] row : rows) {
            UUID jdId = (UUID) row[0];
            String jobTitle = (String) row[1];
            String companyName = (String) row[2];
            String dom = (String) row[3];
            String exp = (String) row[4];
            String kv = (String) row[5];
            BigDecimal minSal = (BigDecimal) row[6];
            BigDecimal maxSal = (BigDecimal) row[7];
            String desc = (String) row[8];
            double similarity = row[9] == null ? 0d : ((Number) row[9]).doubleValue();
            JdSearchResultDto dto = new JdSearchResultDto(jdId, jobTitle, companyName, dom, exp, kv, minSal, maxSal, desc, similarity);
            dto.setCompanyIndustry((String) row[10]);
            dto.setExperience((String) row[11]);
            dto.setSeniority((String) row[12]);
            dto.setWorkType((String) row[13]);
            dto.setWorkSchedule((String) row[14]);
            dto.setCreatedAt(toInstant(row[15]));
            dtos.add(dto);
        }
        return dtos;
    }

    private java.time.Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof java.time.Instant instant) return instant;
        if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
        if (value instanceof java.time.OffsetDateTime offsetDateTime) return offsetDateTime.toInstant();
        if (value instanceof java.util.Date date) return date.toInstant();
        throw new IllegalStateException("Unsupported created_at value type: " + value.getClass().getName());
    }
}
