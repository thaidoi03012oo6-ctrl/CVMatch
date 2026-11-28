package com.recruitment.ai.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "saved_jobs", uniqueConstraints = @UniqueConstraint(name = "uq_saved_job_candidate_jd", columnNames = {"candidate_id", "jd_id"}))
public class SavedJob {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "saved_job_id")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id", nullable = false)
    private Candidate candidate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "jd_id", nullable = false)
    private Jd jd;

    @Column(name = "saved_at", nullable = false)
    private Instant savedAt = Instant.now();

    public UUID getId() { return id; }
    public Candidate getCandidate() { return candidate; }
    public void setCandidate(Candidate candidate) { this.candidate = candidate; }
    public Jd getJd() { return jd; }
    public void setJd(Jd jd) { this.jd = jd; }
    public Instant getSavedAt() { return savedAt; }
    public void setSavedAt(Instant savedAt) { this.savedAt = savedAt; }
}
