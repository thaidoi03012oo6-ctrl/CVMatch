package com.recruitment.ai.controller;

import com.recruitment.ai.dto.response.JdSearchResultDto;
import com.recruitment.ai.dto.request.CreateJdRequest;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.Recruitment;
import com.recruitment.ai.repository.ApplyJobRepository;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.repository.RecruitmentRepository;
import com.recruitment.ai.repository.SuggestedMatchRepository;
import com.recruitment.ai.repository.SavedJobRepository;
import com.recruitment.ai.service.JdProcessingService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/jds")
public class JdController {

    private final JdProcessingService jdProcessingService;
    private final RecruitmentRepository recruitmentRepository;
    private final JdRepository jdRepository;
    private final ApplyJobRepository applyJobRepository;
    private final SuggestedMatchRepository suggestedMatchRepository;
    private final SavedJobRepository savedJobRepository;

    public JdController(
            JdProcessingService jdProcessingService,
            RecruitmentRepository recruitmentRepository,
            JdRepository jdRepository,
            ApplyJobRepository applyJobRepository,
            SuggestedMatchRepository suggestedMatchRepository,
            SavedJobRepository savedJobRepository) {
        this.jdProcessingService = jdProcessingService;
        this.recruitmentRepository = recruitmentRepository;
        this.jdRepository = jdRepository;
        this.applyJobRepository = applyJobRepository;
        this.suggestedMatchRepository = suggestedMatchRepository;
        this.savedJobRepository = savedJobRepository;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<Jd> uploadJd(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {

        UUID recruiterId = UUID.fromString(authentication.getName());
        Recruitment recruitment = recruitmentRepository.findById(recruiterId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thông tin Nhà tuyển dụng!"));

        Jd savedJd = jdProcessingService.processAndSaveJdFromSinglePdf(file, recruitment);
        return ResponseEntity.ok(savedJd);
    }

    @PostMapping(value = "/manual", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<Jd> createJdFromForm(@Valid @RequestBody CreateJdRequest request, Authentication authentication) {
        UUID recruiterId = UUID.fromString(authentication.getName());
        Recruitment recruitment = recruitmentRepository.findById(recruiterId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thông tin nhà tuyển dụng!"));
        return ResponseEntity.ok(jdProcessingService.processAndSaveJdFromForm(request, recruitment));
    }

    @GetMapping("/my-jds")
    @PreAuthorize("hasRole('RECRUITMENT')")
    public ResponseEntity<List<Jd>> getMyJds(Authentication authentication) {
        UUID recruiterId = UUID.fromString(authentication.getName());
        Recruitment recruitment = recruitmentRepository.findById(recruiterId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thông tin Nhà tuyển dụng!"));

        return ResponseEntity.ok(jdRepository.findByRecruitment(recruitment));
    }

    @GetMapping("/search")
    public ResponseEntity<List<JdSearchResultDto>> searchJds(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String domain,
            @RequestParam(required = false) String companyIndustry,
            @RequestParam(required = false) String experience,
            @RequestParam(required = false) String seniority,
            @RequestParam(required = false) String workType,
            @RequestParam(required = false) String workSchedule,
            @RequestParam(required = false) java.time.LocalDate postedAfter,
            @RequestParam(required = false) String khuVuc,
            @RequestParam(required = false) BigDecimal minSalary,
            @RequestParam(required = false) BigDecimal maxSalary,
            @RequestParam(defaultValue = "10") int topK,
            @RequestParam(defaultValue = "0") int offset) {

        List<JdSearchResultDto> results = jdProcessingService.searchJds(keyword, domain, khuVuc, companyIndustry,
                experience, seniority, workType, workSchedule, postedAfter, minSalary, maxSalary, topK, offset);
        return ResponseEntity.ok(results);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Jd> getJdById(@PathVariable UUID id) {
        return jdRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('RECRUITMENT', 'ADMIN')")
    public ResponseEntity<?> updateJd(
            @PathVariable UUID id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {

        Jd jd = jdRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy JD: " + id));

        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        UUID currentUserId = UUID.fromString(authentication.getName());

        if (!isAdmin && !jd.getRecruitment().getUserId().equals(currentUserId)) {
            return ResponseEntity.status(403).body(Map.of("error", "Bạn không có quyền chỉnh sửa JD này"));
        }

        if (body.containsKey("jobTitle")) jd.setJobTitle(body.get("jobTitle"));
        if (body.containsKey("domain")) jd.setDomain(body.get("domain"));
        if (body.containsKey("experience")) jd.setExperience(body.get("experience"));
        if (body.containsKey("seniority")) jd.setSeniority(body.get("seniority"));
        if (body.containsKey("workType")) jd.setWorkType(body.get("workType"));
        if (body.containsKey("workSchedule")) jd.setWorkSchedule(body.get("workSchedule"));
        if (body.containsKey("khuVuc")) jd.setKhuVuc(body.get("khuVuc"));
        if (body.containsKey("status")) {
            String requestedStatus = body.get("status");
            if (!List.of("OPEN", "CLOSED").contains(requestedStatus)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Trạng thái tin chỉ có thể là OPEN hoặc CLOSED"));
            }
            jd.setStatus(requestedStatus);
        }
        if (body.containsKey("minSalary") && body.get("minSalary") != null && !body.get("minSalary").isBlank()) {
            try { jd.setMinSalary(new BigDecimal(body.get("minSalary"))); } catch (Exception ignored) {}
        }
        if (body.containsKey("maxSalary") && body.get("maxSalary") != null && !body.get("maxSalary").isBlank()) {
            try { jd.setMaxSalary(new BigDecimal(body.get("maxSalary"))); } catch (Exception ignored) {}
        }

        jdRepository.save(jd);
        return ResponseEntity.ok(Map.of("message", "Cập nhật JD thành công", "jdId", jd.getJdId()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('RECRUITMENT', 'ADMIN')")
    @Transactional
    public ResponseEntity<?> deleteJd(@PathVariable UUID id, Authentication authentication) {
        Jd jd = jdRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy JD: " + id));

        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        UUID currentUserId = UUID.fromString(authentication.getName());

        if (!isAdmin && !jd.getRecruitment().getUserId().equals(currentUserId)) {
            return ResponseEntity.status(403).body(Map.of("error", "Bạn không có quyền xóa JD này"));
        }

        if (applyJobRepository.existsByJd(jd) || savedJobRepository.existsByJd_JdId(jd.getJdId())) {
            jd.setStatus("CLOSED");
            jdRepository.save(jd);
            return ResponseEntity.ok(Map.of("message", "Đã đóng bài tuyển dụng; hồ sơ ứng tuyển được giữ nguyên"));
        }
        suggestedMatchRepository.deleteByJd(jd);
        jdRepository.delete(jd);

        return ResponseEntity.ok(Map.of("message", "Xóa JD thành công"));
    }
}
