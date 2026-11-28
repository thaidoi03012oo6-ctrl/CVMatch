package com.recruitment.ai.controller;

import com.recruitment.ai.dto.request.ApplyJobRequest;
import com.recruitment.ai.dto.response.ApplyJobDto;
import com.recruitment.ai.entity.*;
import com.recruitment.ai.repository.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import com.recruitment.ai.service.MatchingService;
import com.recruitment.ai.dto.response.MatchEvaluationDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/apply")
public class ApplyJobController {

    private final ApplyJobRepository applyJobRepository;
    private final CvRepository cvRepository;
    private final JdRepository jdRepository;
    private final CandidateRepository candidateRepository;
    private final RecruitmentRepository recruitmentRepository;
    private final MatchingService matchingService;

    public ApplyJobController(
            ApplyJobRepository applyJobRepository,
            CvRepository cvRepository,
            JdRepository jdRepository,
            CandidateRepository candidateRepository,
            RecruitmentRepository recruitmentRepository,
            MatchingService matchingService) {
        this.applyJobRepository = applyJobRepository;
        this.cvRepository = cvRepository;
        this.jdRepository = jdRepository;
        this.candidateRepository = candidateRepository;
        this.recruitmentRepository = recruitmentRepository;
        this.matchingService = matchingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CANDIDATE')")
    @Transactional
    public ResponseEntity<?> applyJob(@RequestBody ApplyJobRequest request, Authentication auth) {
        UUID candidateId = UUID.fromString(auth.getName());
        Candidate candidate = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy ứng viên"));

        Cv cv = cvRepository.findById(request.getCvId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy CV"));

        if (!cv.getCandidate().getUserId().equals(candidate.getUserId())) {
            return ResponseEntity.status(403).body(Map.of("error", "CV không thuộc về bạn"));
        }

        Jd jd = jdRepository.findByIdForUpdate(request.getJdId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy JD"));
        if (!"OPEN".equalsIgnoreCase(jd.getStatus())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Tin tuyển dụng đã đóng"));
        }
        if (jd.getDeadline() != null && jd.getDeadline().isBefore(LocalDate.now())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Tin tuyển dụng đã hết hạn"));
        }

        if (applyJobRepository.existsByCandidateIdAndJd_JdId(candidateId, jd.getJdId())
                || applyJobRepository.findByCandidateIdAndJdId(candidateId, jd.getJdId()).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Bạn đã ứng tuyển vào vị trí này rồi"));
        }

        ApplyJob apply = new ApplyJob();
        apply.setCv(cv);
        apply.setCandidateId(candidateId);
        apply.setJd(jd);
        apply.setStatus("PENDING");
        apply.setCvTitleSnapshot(cv.getCvTitle());
        apply.setCvTextSnapshot(cv.getRawText());
        apply.setCvFileUrlSnapshot(cv.getFileUrl());
        apply.setCvMetadataSnapshot(cv.getMetaData());
        applyJobRepository.save(apply);

        return ResponseEntity.ok(Map.of("message", "Ứng tuyển thành công", "applyId", apply.getApplyId()));
    }

    @GetMapping("/candidate")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<List<ApplyJobDto>> getCandidateApplications(
            @RequestParam(required = false) UUID cvId,
            Authentication auth) {
        UUID candidateId = UUID.fromString(auth.getName());
        List<ApplyJob> applies;
        if (cvId != null) {
            applies = applyJobRepository.findByCandidateIdAndCvId(candidateId, cvId);
        } else {
            applies = applyJobRepository.findByCandidateId(candidateId);
        }
        return ResponseEntity.ok(applies.stream().map(this::toDto).toList());
    }

    @GetMapping("/recruiter")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<?> getRecruiterApplications(Authentication auth,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID jdId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String fit,
            @RequestParam(required = false) String keyword) {
        UUID recruiterId = UUID.fromString(auth.getName());
        PageRequest request = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
        Page<ApplyJobDto> applies = applyJobRepository.findRecruiterApplications(recruiterId, jdId,
                blankToNull(status), blankToNull(fit), blankToNull(keyword), request).map(this::toDto);
        return ResponseEntity.ok(applies);
    }

    @GetMapping("/recruiter/stats")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<Map<String, Object>> getRecruiterApplicationStats(Authentication auth,
            @RequestParam(required = false) UUID jdId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String fit,
            @RequestParam(required = false) String keyword) {
        Object[] row = applyJobRepository.getRecruiterApplicationStats(UUID.fromString(auth.getName()), jdId,
                blankToNull(status), blankToNull(fit), blankToNull(keyword));
        Object[] values = row != null && row.length == 1 && row[0] instanceof Object[] nested ? nested : row;
        String[] names = {"total", "unscored", "lowFit", "reviewFit", "highFit", "interviewing", "probation", "hired", "rejected"};
        Map<String, Object> stats = new LinkedHashMap<>();
        if (values != null) for (int i = 0; i < Math.min(values.length, names.length); i++) stats.put(names[i], values[i]);
        return ResponseEntity.ok(stats);
    }

    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    @PutMapping("/{applyId}/status")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<?> updateStatus(@PathVariable UUID applyId, @RequestBody Map<String, String> body, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn ứng tuyển"));

        UUID recruiterId = UUID.fromString(auth.getName());
        if (!apply.getJd().getRecruitment().getUserId().equals(recruiterId)) {
            return ResponseEntity.status(403).body(Map.of("error", "Bạn không có quyền cập nhật đơn này"));
        }

        String status = body.get("status");
        if (status == null || !List.of("PENDING", "REVIEWING", "INTERVIEW", "PROBATION", "HIRED", "ACCEPTED", "REJECTED", "WITHDRAWN").contains(status)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Trạng thái không hợp lệ"));
        }

        apply.setStatus(status);
        applyJobRepository.save(apply);
        return ResponseEntity.ok(Map.of("message", "Cập nhật thành công", "status", status));
    }

    @GetMapping("/{applyId}")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'RECRUITMENT', 'ADMIN')")
    public ResponseEntity<?> getApplicationDetail(@PathVariable UUID applyId, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId).orElse(null);
        if (apply == null) return ResponseEntity.notFound().build();
        if (!canAccessApplication(apply, auth)) return ResponseEntity.status(403).body(Map.of("error", "Bạn không có quyền xem hồ sơ này"));
        Candidate candidate = apply.getCv().getCandidate();
        String submittedCvText = apply.getCvTextSnapshot();
        boolean hasSubmittedCvSnapshot = submittedCvText != null && !submittedCvText.isBlank();
        if (!hasSubmittedCvSnapshot) submittedCvText = Objects.toString(apply.getCv().getRawText(), "");
        boolean simulatedScore = apply.isDemoData()
                && (apply.getEvaluationReason() == null || apply.getEvaluationReason().isBlank()
                    || apply.getEvaluationReason().startsWith("Dữ liệu demo")
                    || apply.getEvaluationReason().startsWith("Điểm giả lập"));
        return ResponseEntity.ok(Map.ofEntries(
                Map.entry("applyId", apply.getApplyId()), Map.entry("candidateName", candidate.getFullName()),
                Map.entry("candidateEmail", candidate.getEmail()), Map.entry("candidatePhone", Objects.toString(candidate.getPhone(), "")),
                Map.entry("candidateAddress", Objects.toString(candidate.getAddress(), "")),
                Map.entry("jobTitle", apply.getJd().getJobTitle()), Map.entry("companyName", apply.getJd().getRecruitment().getCompanyName()),
                Map.entry("applyTime", apply.getApplyTime()), Map.entry("status", apply.getStatus()),
                Map.entry("cvTitle", Objects.toString(apply.getCvTitleSnapshot(), apply.getCv().getCvTitle())),
                Map.entry("cvText", submittedCvText),
                Map.entry("cvTextSource", hasSubmittedCvSnapshot ? "SUBMITTED_COPY"
                        : (submittedCvText.isBlank() ? "MISSING" : "CURRENT_CV_FALLBACK")),
                Map.entry("cvMetadata", Objects.toString(apply.getCvMetadataSnapshot(), "{}")),
                Map.entry("matchScore", apply.getMatchScore() == null ? "" : apply.getMatchScore()),
                Map.entry("demoData", apply.isDemoData()),
                Map.entry("scoreSimulated", simulatedScore),
                Map.entry("evaluationReason", Objects.toString(apply.getEvaluationReason(), "")),
                Map.entry("evaluationGaps", Objects.toString(apply.getEvaluationGaps(), "")),
                Map.entry("evaluationRecommendations", Objects.toString(apply.getEvaluationRecommendations(), "")),
                Map.entry("evaluatedAt", Objects.toString(apply.getEvaluatedAt(), "")),
                Map.entry("cvFileAvailable", hasStoredFile(apply.getCvFileUrlSnapshot()))
        ));
    }

    @PutMapping("/{applyId}/note")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<?> updateInternalNote(@PathVariable UUID applyId, @RequestBody Map<String, String> body, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId).orElse(null);
        if (apply == null) return ResponseEntity.notFound().build();
        if (!canAccessApplication(apply, auth)) return ResponseEntity.status(403).body(Map.of("error", "Bạn không có quyền sửa ghi chú này"));
        String note = body.getOrDefault("note", "");
        if (note.length() > 5000) return ResponseEntity.badRequest().body(Map.of("error", "Ghi chú tối đa 5.000 ký tự"));
        apply.setInternalNote(note);
        applyJobRepository.save(apply);
        return ResponseEntity.ok(Map.of("message", "Đã lưu ghi chú nội bộ"));
    }

    @PostMapping("/{applyId}/evaluate")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<?> evaluateApplication(@PathVariable UUID applyId, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId).orElse(null);
        if (apply == null) return ResponseEntity.notFound().build();
        if (!canAccessApplication(apply, auth)) return ResponseEntity.status(403).body(Map.of("error", "Bạn không có quyền đánh giá hồ sơ này"));
        MatchEvaluationDto result = matchingService.evaluateApplication(applyId);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{applyId}/note")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<?> getInternalNote(@PathVariable UUID applyId, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId).orElse(null);
        if (apply == null) return ResponseEntity.notFound().build();
        if (!canAccessApplication(apply, auth)) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(Map.of("note", Objects.toString(apply.getInternalNote(), "")));
    }

    @PutMapping("/{applyId}/withdraw")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<?> withdrawApplication(@PathVariable UUID applyId, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId).orElse(null);
        if (apply == null) return ResponseEntity.notFound().build();
        if (!apply.getCv().getCandidate().getUserId().toString().equals(auth.getName())) return ResponseEntity.status(403).build();
        if (List.of("HIRED", "ACCEPTED", "REJECTED", "WITHDRAWN").contains(apply.getStatus())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Hồ sơ đã kết thúc, không thể rút"));
        }
        apply.setStatus("WITHDRAWN");
        applyJobRepository.save(apply);
        return ResponseEntity.ok(Map.of("message", "Đã rút hồ sơ ứng tuyển"));
    }

    @GetMapping("/{applyId}/cv-file")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'RECRUITMENT', 'ADMIN')")
    public ResponseEntity<Resource> getSubmittedCvFile(@PathVariable UUID applyId, Authentication auth) {
        ApplyJob apply = applyJobRepository.findById(applyId).orElse(null);
        if (apply == null) return ResponseEntity.notFound().build();
        if (!canAccessApplication(apply, auth)) return ResponseEntity.status(403).build();
        String fileUrl = apply.getCvFileUrlSnapshot();
        if (!hasStoredFile(fileUrl)) return ResponseEntity.notFound().build();
        java.nio.file.Path path = java.nio.file.Path.of(fileUrl).toAbsolutePath().normalize();
        Resource resource = new FileSystemResource(path);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"submitted-cv.pdf\"")
                .body(resource);
    }

    private boolean canAccessApplication(ApplyJob apply, Authentication auth) {
        UUID userId = UUID.fromString(auth.getName());
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))
                || (auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CANDIDATE"))
                    && apply.getCv().getCandidate().getUserId().equals(userId))
                || (auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_RECRUITMENT"))
                    && apply.getJd().getRecruitment().getUserId().equals(userId));
    }

    private boolean hasStoredFile(String fileUrl) {
        return fileUrl != null && !fileUrl.isBlank() && !"manual-input".equals(fileUrl)
                && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(fileUrl));
    }

    private ApplyJobDto toDto(ApplyJob a) {
        ApplyJobDto dto = new ApplyJobDto();
        dto.setApplyId(a.getApplyId());
        dto.setCvId(a.getCv().getCvId());
        dto.setCvTitle(Objects.toString(a.getCvTitleSnapshot(), a.getCv().getCvTitle()));
        dto.setCandidateName(a.getCv().getCandidate().getFullName());
        dto.setJdId(a.getJd().getJdId());
        dto.setJobTitle(a.getJd().getJobTitle());
        dto.setCompanyName(a.getJd().getRecruitment().getCompanyName());
        dto.setStatus(a.getStatus());
        dto.setApplyTime(a.getApplyTime());
        dto.setMatchScore(a.getMatchScore());
        dto.setDemoData(a.isDemoData());
        dto.setEvaluationReason(a.getEvaluationReason());
        dto.setEvaluatedAt(a.getEvaluatedAt());
        return dto;
    }
}
