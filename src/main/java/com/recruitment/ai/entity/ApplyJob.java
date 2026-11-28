package com.recruitment.ai.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "apply_jobs", uniqueConstraints = {
    @UniqueConstraint(name = "uq_cv_jd_apply", columnNames = {"cv_id", "jd_id"})
})
public class ApplyJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "apply_id")
    private UUID applyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cv_id", nullable = false)
    private Cv cv;

    // Stored alongside the CV relation so duplicate applications with a second CV are rejected.
    @Column(name = "candidate_id")
    private UUID candidateId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "jd_id", nullable = false)
    private Jd jd;

    @Column(name = "apply_time")
    private Instant applyTime = Instant.now();

    @Column(name = "match_score", precision = 5, scale = 2)
    private BigDecimal matchScore;

    @Column(name = "status")
    private String status = "PENDING";

    @Column(name = "demo_data")
    private Boolean demoData = false;

    @Column(name = "cv_title_snapshot", columnDefinition = "TEXT")
    private String cvTitleSnapshot;

    @Column(name = "cv_text_snapshot", columnDefinition = "TEXT")
    private String cvTextSnapshot;

    @Column(name = "cv_file_url_snapshot", columnDefinition = "TEXT")
    private String cvFileUrlSnapshot;

    @Column(name = "cv_metadata_snapshot", columnDefinition = "TEXT")
    private String cvMetadataSnapshot;

    @Column(name = "evaluation_reason", columnDefinition = "TEXT")
    private String evaluationReason;

    @Column(name = "evaluation_gaps", columnDefinition = "TEXT")
    private String evaluationGaps;

    @Column(name = "evaluation_recommendations", columnDefinition = "TEXT")
    private String evaluationRecommendations;

    @Column(name = "evaluated_at")
    private Instant evaluatedAt;

    @Column(name = "internal_note", columnDefinition = "TEXT")
    private String internalNote;

    public ApplyJob() {}

    public UUID getApplyId() { return applyId; }
    public void setApplyId(UUID applyId) { this.applyId = applyId; }

    public Cv getCv() { return cv; }
    public void setCv(Cv cv) { this.cv = cv; }

    public UUID getCandidateId() { return candidateId; }
    public void setCandidateId(UUID candidateId) { this.candidateId = candidateId; }

    public Jd getJd() { return jd; }
    public void setJd(Jd jd) { this.jd = jd; }

    public Instant getApplyTime() { return applyTime; }
    public void setApplyTime(Instant applyTime) { this.applyTime = applyTime; }

    public BigDecimal getMatchScore() { return matchScore; }
    public void setMatchScore(BigDecimal matchScore) { this.matchScore = matchScore; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public boolean isDemoData() { return Boolean.TRUE.equals(demoData); }
    public void setDemoData(boolean demoData) { this.demoData = demoData; }

    public String getCvTitleSnapshot() { return cvTitleSnapshot; }
    public void setCvTitleSnapshot(String cvTitleSnapshot) { this.cvTitleSnapshot = cvTitleSnapshot; }
    public String getCvTextSnapshot() { return cvTextSnapshot; }
    public void setCvTextSnapshot(String cvTextSnapshot) { this.cvTextSnapshot = cvTextSnapshot; }
    public String getCvFileUrlSnapshot() { return cvFileUrlSnapshot; }
    public void setCvFileUrlSnapshot(String cvFileUrlSnapshot) { this.cvFileUrlSnapshot = cvFileUrlSnapshot; }
    public String getCvMetadataSnapshot() { return cvMetadataSnapshot; }
    public void setCvMetadataSnapshot(String cvMetadataSnapshot) { this.cvMetadataSnapshot = cvMetadataSnapshot; }
    public String getEvaluationReason() { return evaluationReason; }
    public void setEvaluationReason(String evaluationReason) { this.evaluationReason = evaluationReason; }
    public String getEvaluationGaps() { return evaluationGaps; }
    public void setEvaluationGaps(String evaluationGaps) { this.evaluationGaps = evaluationGaps; }
    public String getEvaluationRecommendations() { return evaluationRecommendations; }
    public void setEvaluationRecommendations(String evaluationRecommendations) { this.evaluationRecommendations = evaluationRecommendations; }
    public Instant getEvaluatedAt() { return evaluatedAt; }
    public void setEvaluatedAt(Instant evaluatedAt) { this.evaluatedAt = evaluatedAt; }
    public String getInternalNote() { return internalNote; }
    public void setInternalNote(String internalNote) { this.internalNote = internalNote; }
}
