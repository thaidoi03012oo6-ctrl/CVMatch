package com.recruitment.ai.service;

import com.recruitment.ai.dto.response.JdMatchEvaluationDto;
import com.recruitment.ai.dto.response.MatchEvaluationDto;
import com.recruitment.ai.entity.Cv;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.SuggestedMatch;
import com.recruitment.ai.repository.CvRepository;
import com.recruitment.ai.repository.ApplyJobRepository;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.repository.SuggestedMatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Objects;

@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);

    private final JdRepository jdRepository;
    private final CvRepository cvRepository;
    private final EmbeddingHelperService embeddingHelper;
    private final GeminiEvaluationService geminiEvaluationService;
    private final SuggestedMatchRepository suggestedMatchRepository;
    private final ApplyJobRepository applyJobRepository;

    public MatchingService(
            JdRepository jdRepository,
            CvRepository cvRepository,
            EmbeddingHelperService embeddingHelper,
            GeminiEvaluationService geminiEvaluationService,
            SuggestedMatchRepository suggestedMatchRepository,
            ApplyJobRepository applyJobRepository) {
        this.jdRepository = jdRepository;
        this.cvRepository = cvRepository;
        this.embeddingHelper = embeddingHelper;
        this.geminiEvaluationService = geminiEvaluationService;
        this.suggestedMatchRepository = suggestedMatchRepository;
        this.applyJobRepository = applyJobRepository;
    }

    public record CvVectorItem(UUID cvId, String cvTitle, String candidateName, String domain, String rawText, double similarityScore) {}
    public record JdVectorItem(UUID jdId, String jobTitle, String companyName, String domain, String rawText, double similarityScore) {}

    @Transactional
    public MatchEvaluationDto evaluateApplication(UUID applyId) {
        var application = applyJobRepository.findById(applyId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hồ sơ ứng tuyển"));
        Cv cv = application.getCv();
        Jd jd = application.getJd();
        String cvText = application.getCvTextSnapshot();
        if (cvText == null || cvText.isBlank()) cvText = cv.getRawText();
        GeminiEvaluationService.EvaluationResult result = cvText == null || cvText.isBlank()
                ? new GeminiEvaluationService.EvaluationResult(null, "Chưa đủ dữ liệu để đánh giá: CV nộp không có nội dung văn bản.", List.of(), List.of())
                : geminiEvaluationService.evaluateMatch(jd.getJobTitle(), jd.getDescription(),
                        Objects.toString(application.getCvTitleSnapshot(), cv.getCvTitle()), cvText);
        application.setMatchScore(result.matchScore() == null ? null : BigDecimal.valueOf(result.matchScore()));
        application.setEvaluationReason(result.detailedReason());
        application.setEvaluationGaps(String.join("\n", result.skillGaps()));
        application.setEvaluationRecommendations(String.join("\n", result.recommendations()));
        application.setEvaluatedAt(result.matchScore() == null ? null : Instant.now());
        applyJobRepository.save(application);
        return new MatchEvaluationDto(cv.getCvId(), cv.getCandidate().getFullName(),
                Objects.toString(application.getCvTitleSnapshot(), cv.getCvTitle()), cv.getDomain(), 0,
                result.matchScore(), result.detailedReason(), result.skillGaps(), result.recommendations());
    }

    @Transactional
    public List<MatchEvaluationDto> matchCvsForJd(UUID jdId, int topK, String domainFilter) {
        log.info("Matching CVs cho JD: {}, TopK: {}", jdId, topK);

        Jd jd = jdRepository.findById(jdId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy JD: " + jdId));

        String jdVector = jd.getVector();
        if (jdVector == null || jdVector.isBlank()) {
            jdVector = embeddingHelper.embedToPgVectorString(jd.getJobTitle() + " " + jd.getDescription());
            jd.setVector(jdVector);
            jdRepository.save(jd);
        }

        List<Object[]> rawCandidates = cvRepository.findAppliedCvsForJd(jdId, jdVector,
                Math.max(1, Math.min(topK, 100)), domainFilter);
        List<MatchEvaluationDto> evaluations = new ArrayList<>();

        for (Object[] row : rawCandidates) {
            UUID cvId = (UUID) row[0];
            String cvTitle = (String) row[1];
            String candidateName = (String) row[2];
            String domain = (String) row[3];
            String rawCvText = (String) row[4];
            double vectorSim = row[5] == null ? 0d : ((Number) row[5]).doubleValue();

            GeminiEvaluationService.EvaluationResult eval = geminiEvaluationService.evaluateMatch(
                    jd.getJobTitle(),
                    jd.getDescription(),
                    cvTitle,
                    rawCvText
            );

            MatchEvaluationDto dto = new MatchEvaluationDto(
                    cvId,
                    candidateName,
                    cvTitle,
                    domain,
                    vectorSim,
                    eval.matchScore(),
                    eval.detailedReason(),
                    eval.skillGaps(),
                    eval.recommendations()
            );
            evaluations.add(dto);

            applyJobRepository.findByCvAndJd(cvRepository.getReferenceById(cvId), jd).ifPresent(application -> {
                application.setMatchScore(eval.matchScore() == null ? null : BigDecimal.valueOf(eval.matchScore()));
                application.setEvaluationReason(eval.detailedReason());
                application.setEvaluationGaps(String.join("\n", eval.skillGaps()));
                application.setEvaluationRecommendations(String.join("\n", eval.recommendations()));
                application.setEvaluatedAt(eval.matchScore() == null ? null : Instant.now());
                applyJobRepository.save(application);
            });

            Cv cv = cvRepository.findById(cvId).orElse(null);
            if (cv != null) {
                SuggestedMatch suggestedMatch = suggestedMatchRepository.findByCvAndJd(cv, jd)
                        .orElseGet(() -> {
                            SuggestedMatch sm = new SuggestedMatch();
                            sm.setCv(cv);
                            sm.setJd(jd);
                            return sm;
                        });
                suggestedMatch.setSimilarityScore(BigDecimal.valueOf(eval.matchScore()));
                suggestedMatch.setMatchDate(Instant.now());
                suggestedMatchRepository.save(suggestedMatch);
            }
        }

        evaluations.sort(java.util.Comparator.comparing(MatchEvaluationDto::getMatchScore,
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        return evaluations;
    }

    public List<CvVectorItem> searchCvsByKeyword(String keyword, int topK, String domainFilter, UUID recruiterId) {
        String queryVector = embeddingHelper.embedToPgVectorString(keyword);
        List<Object[]> rows = recruiterId == null
                ? cvRepository.findTopKCvsByVectorSimilarity(queryVector, Math.max(1, Math.min(topK, 100)), domainFilter)
                : cvRepository.findAppliedCvsForRecruiter(queryVector, recruiterId, Math.max(1, Math.min(topK, 100)), domainFilter);
        List<CvVectorItem> items = new ArrayList<>();
        for (Object[] row : rows) {
            items.add(new CvVectorItem(
                    (UUID) row[0],
                    (String) row[1],
                    (String) row[2],
                    (String) row[3],
                    (String) row[4],
                    ((Number) row[5]).doubleValue()
            ));
        }
        return items;
    }

    @Transactional
    public List<JdMatchEvaluationDto> matchJdsForCv(UUID cvId, int topK, String domainFilter) {
        log.info("Matching JDs cho CV: {}, TopK: {}", cvId, topK);

        Cv cv = cvRepository.findById(cvId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy CV: " + cvId));

        String cvVector = cv.getVector();
        if (cvVector == null || cvVector.isBlank()) {
            cvVector = embeddingHelper.embedToPgVectorString(cv.getCvTitle() + " " + cv.getRawText());
            cv.setVector(cvVector);
            cvRepository.save(cv);
        }

        List<Object[]> rows = jdRepository.findTopKJdsByVectorSimilarity(cvVector, topK, domainFilter);
        List<JdMatchEvaluationDto> evaluations = new ArrayList<>();

        for (Object[] row : rows) {
            UUID jdId = (UUID) row[0];
            String jobTitle = (String) row[1];
            String companyName = (String) row[2];
            String domain = (String) row[3];
            String rawJdText = (String) row[4];
            double vectorSim = row[5] == null ? 0d : ((Number) row[5]).doubleValue();

            GeminiEvaluationService.EvaluationResult eval = (cv.getRawText() == null || cv.getRawText().isBlank())
                    ? new GeminiEvaluationService.EvaluationResult(null, "Chưa đủ dữ liệu để đánh giá: CV chưa có nội dung văn bản.", List.of(), List.of())
                    : geminiEvaluationService.evaluateMatch(
                    jobTitle,
                    rawJdText,
                    cv.getCvTitle(),
                    cv.getRawText()
            );

            JdMatchEvaluationDto dto = new JdMatchEvaluationDto(
                    jdId,
                    jobTitle,
                    companyName,
                    domain,
                    vectorSim,
                    eval.matchScore(),
                    eval.detailedReason(),
                    eval.skillGaps(),
                    eval.recommendations()
            );
            evaluations.add(dto);

            Jd jd = jdRepository.findById(jdId).orElse(null);
            if (jd != null) {
                SuggestedMatch suggestedMatch = suggestedMatchRepository.findByCvAndJd(cv, jd)
                        .orElseGet(() -> {
                            SuggestedMatch sm = new SuggestedMatch();
                            sm.setCv(cv);
                            sm.setJd(jd);
                            return sm;
                        });
                suggestedMatch.setSimilarityScore(BigDecimal.valueOf(eval.matchScore()));
                suggestedMatch.setMatchDate(Instant.now());
                suggestedMatchRepository.save(suggestedMatch);
            }
        }

        evaluations.sort(java.util.Comparator.comparing(JdMatchEvaluationDto::getMatchScore,
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        return evaluations;
    }
}
