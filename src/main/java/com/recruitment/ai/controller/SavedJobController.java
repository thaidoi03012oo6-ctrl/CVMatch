package com.recruitment.ai.controller;

import com.recruitment.ai.dto.request.SaveJobRequest;
import com.recruitment.ai.dto.response.JdSearchResultDto;
import com.recruitment.ai.entity.Candidate;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.SavedJob;
import com.recruitment.ai.repository.CandidateRepository;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.repository.SavedJobRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/saved-jobs")
@PreAuthorize("hasRole('CANDIDATE')")
public class SavedJobController {
    private final SavedJobRepository savedJobRepository;
    private final CandidateRepository candidateRepository;
    private final JdRepository jdRepository;

    public SavedJobController(SavedJobRepository savedJobRepository, CandidateRepository candidateRepository, JdRepository jdRepository) {
        this.savedJobRepository = savedJobRepository;
        this.candidateRepository = candidateRepository;
        this.jdRepository = jdRepository;
    }

    @GetMapping
    public ResponseEntity<List<JdSearchResultDto>> list(Authentication auth) {
        UUID candidateId = UUID.fromString(auth.getName());
        return ResponseEntity.ok(savedJobRepository.findSavedWithJobDetails(candidateId).stream()
                .map(saved -> toDto(saved.getJd())).toList());
    }

    @PostMapping
    public ResponseEntity<?> save(@jakarta.validation.Valid @RequestBody SaveJobRequest request, Authentication auth) {
        UUID candidateId = UUID.fromString(auth.getName());
        if (savedJobRepository.findByCandidate_UserIdAndJd_JdId(candidateId, request.jdId()).isPresent()) {
            return ResponseEntity.ok(Map.of("message", "Tin tuyển dụng đã có trong danh sách đã lưu"));
        }
        Candidate candidate = candidateRepository.findById(candidateId).orElse(null);
        Jd jd = jdRepository.findById(request.jdId()).orElse(null);
        if (candidate == null || jd == null) return ResponseEntity.notFound().build();
        SavedJob saved = new SavedJob();
        saved.setCandidate(candidate);
        saved.setJd(jd);
        savedJobRepository.save(saved);
        return ResponseEntity.ok(Map.of("message", "Đã lưu tin tuyển dụng"));
    }

    @DeleteMapping("/{jdId}")
    public ResponseEntity<?> remove(@PathVariable UUID jdId, Authentication auth) {
        UUID candidateId = UUID.fromString(auth.getName());
        SavedJob saved = savedJobRepository.findByCandidate_UserIdAndJd_JdId(candidateId, jdId).orElse(null);
        if (saved == null) return ResponseEntity.notFound().build();
        savedJobRepository.delete(saved);
        return ResponseEntity.ok(Map.of("message", "Đã bỏ lưu tin tuyển dụng"));
    }

    private JdSearchResultDto toDto(Jd jd) {
        JdSearchResultDto dto = new JdSearchResultDto(jd.getJdId(), jd.getJobTitle(), jd.getRecruitment().getCompanyName(),
                jd.getDomain(), jd.getExperience(), jd.getKhuVuc(), jd.getMinSalary(), jd.getMaxSalary(), jd.getDescription(), 0d);
        dto.setCompanyIndustry(jd.getRecruitment().getIndustry());
        dto.setSaved(true);
        dto.setSeniority(jd.getSeniority());
        dto.setWorkType(jd.getWorkType());
        dto.setWorkSchedule(jd.getWorkSchedule());
        dto.setCreatedAt(jd.getCreatedAt());
        return dto;
    }
}
