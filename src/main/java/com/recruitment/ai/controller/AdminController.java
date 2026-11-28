package com.recruitment.ai.controller;

import com.recruitment.ai.config.DataInitializer;
import com.recruitment.ai.service.DemoDatasetGenerator;
import com.recruitment.ai.service.DemoDataResetService;
import com.recruitment.ai.repository.SavedJobRepository;
import com.recruitment.ai.entity.Cv;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.User;
import com.recruitment.ai.repository.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final CandidateRepository candidateRepository;
    private final RecruitmentRepository recruitmentRepository;
    private final CvRepository cvRepository;
    private final JdRepository jdRepository;
    private final SuggestedMatchRepository suggestedMatchRepository;
    private final ApplyJobRepository applyJobRepository;
    private final DataInitializer dataInitializer;
    private final DemoDatasetGenerator demoDatasetGenerator;
    private final SavedJobRepository savedJobRepository;
    private final DemoDataResetService demoDataResetService;

    public AdminController(
            UserRepository userRepository,
            CandidateRepository candidateRepository,
            RecruitmentRepository recruitmentRepository,
            CvRepository cvRepository,
            JdRepository jdRepository,
            SuggestedMatchRepository suggestedMatchRepository,
            ApplyJobRepository applyJobRepository,
            DataInitializer dataInitializer,
            DemoDatasetGenerator demoDatasetGenerator,
            SavedJobRepository savedJobRepository,
            DemoDataResetService demoDataResetService) {
        this.userRepository = userRepository;
        this.candidateRepository = candidateRepository;
        this.recruitmentRepository = recruitmentRepository;
        this.cvRepository = cvRepository;
        this.jdRepository = jdRepository;
        this.suggestedMatchRepository = suggestedMatchRepository;
        this.applyJobRepository = applyJobRepository;
        this.dataInitializer = dataInitializer;
        this.demoDatasetGenerator = demoDatasetGenerator;
        this.savedJobRepository = savedJobRepository;
        this.demoDataResetService = demoDataResetService;
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getSystemStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalUsers", userRepository.count());
        stats.put("totalCandidates", candidateRepository.count());
        stats.put("totalRecruiters", recruitmentRepository.count());
        stats.put("totalCvs", cvRepository.count());
        stats.put("totalJds", jdRepository.count());
        stats.put("totalMatches", suggestedMatchRepository.count());
        stats.put("totalApplications", applyJobRepository.count());
        return ResponseEntity.ok(stats);
    }

    private <T> List<T> sortByPriorityAndCreatedAt(
            List<T> items,
            ToIntFunction<T> priorityFn,
            Function<T, Instant> createdAtFn) {
        return items.stream()
                .sorted(Comparator.comparingInt(priorityFn)
                        .thenComparing(createdAtFn, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<User>> getAllUsers() {
        List<User> sorted = sortByPriorityAndCreatedAt(
                userRepository.findAll(),
                u -> "LOCKED".equalsIgnoreCase(u.getStatus()) ? 0 : 1,
                User::getCreatedAt);
        return ResponseEntity.ok(sorted);
    }

    @PutMapping("/users/{userId}/toggle-lock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> toggleLockUser(@PathVariable UUID userId, org.springframework.security.core.Authentication auth) {
        User user = userRepository.findById(userId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy người dùng"));
        if (user.getUserId().toString().equals(auth.getName())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Không thể tự khóa tài khoản của chính mình"));
        }
        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
            user.setStatus("ACTIVE");
        } else {
            user.setStatus("LOCKED");
        }
        userRepository.save(user);
        return ResponseEntity.ok(Map.of("message", "Đã cập nhật trạng thái người dùng thành công", "status", user.getStatus()));
    }

    @GetMapping("/cvs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Cv>> getAllCvs() {
        List<Cv> sorted = sortByPriorityAndCreatedAt(
                cvRepository.findAll(),
                c -> "HIDDEN".equalsIgnoreCase(c.getStatus()) ? 0 : 1,
                Cv::getCreatedAt);
        return ResponseEntity.ok(sorted);
    }

    @PutMapping("/cvs/{cvId}/toggle-hide")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> toggleHideCv(@PathVariable UUID cvId) {
        Cv cv = cvRepository.findById(cvId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy CV"));
        if ("HIDDEN".equalsIgnoreCase(cv.getStatus())) {
            cv.setStatus("ACTIVE");
        } else {
            cv.setStatus("HIDDEN");
        }
        cvRepository.save(cv);
        return ResponseEntity.ok(Map.of("message", "Đã cập nhật trạng thái hiển thị CV thành công", "status", cv.getStatus()));
    }

    @PutMapping("/cvs/{cvId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateCv(@PathVariable UUID cvId, @RequestBody Map<String, String> body) {
        Cv cv = cvRepository.findById(cvId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy CV"));
        if (body.containsKey("cvTitle")) cv.setCvTitle(body.get("cvTitle"));
        if (body.containsKey("domain")) cv.setDomain(body.get("domain"));
        if (body.containsKey("experience")) cv.setExperience(body.get("experience"));
        if (body.containsKey("khuVuc")) cv.setKhuVuc(body.get("khuVuc"));
        if (body.containsKey("status")) cv.setStatus(body.get("status"));
        cvRepository.save(cv);
        return ResponseEntity.ok(Map.of("message", "Cập nhật CV thành công"));
    }

    @DeleteMapping("/cvs/{cvId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteCv(@PathVariable UUID cvId) {
        Cv cv = cvRepository.findById(cvId).orElse(null);
        if (cv == null) {
            return ResponseEntity.notFound().build();
        }
        if (applyJobRepository.existsByCv(cv)) return ResponseEntity.status(409).body(Map.of("error", "CV đã được dùng trong hồ sơ ứng tuyển; hãy giữ bản ghi để bảo toàn lịch sử"));
        suggestedMatchRepository.deleteByCv(cv);
        cvRepository.delete(cv);
        return ResponseEntity.ok(Map.of("message", "Xóa CV thành công"));
    }

    @GetMapping("/jds")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Jd>> getAllJds() {
        List<Jd> sorted = sortByPriorityAndCreatedAt(
                jdRepository.findAll(),
                j -> "HIDDEN".equalsIgnoreCase(j.getStatus()) ? 0 : ("OPEN".equalsIgnoreCase(j.getStatus()) ? 2 : 1),
                Jd::getCreatedAt);
        return ResponseEntity.ok(sorted);
    }

    @PutMapping("/jds/{jdId}/toggle-hide")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> toggleHideJd(@PathVariable UUID jdId) {
        Jd jd = jdRepository.findById(jdId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy JD"));
        if ("HIDDEN".equalsIgnoreCase(jd.getStatus())) {
            jd.setStatus("OPEN");
        } else {
            jd.setStatus("HIDDEN");
        }
        jdRepository.save(jd);
        return ResponseEntity.ok(Map.of("message", "Đã cập nhật trạng thái hiển thị JD thành công", "status", jd.getStatus()));
    }

    @PutMapping("/jds/{jdId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateJd(@PathVariable UUID jdId, @RequestBody Map<String, String> body) {
        Jd jd = jdRepository.findById(jdId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy JD"));
        if (body.containsKey("jobTitle")) jd.setJobTitle(body.get("jobTitle"));
        if (body.containsKey("domain")) jd.setDomain(body.get("domain"));
        if (body.containsKey("experience")) jd.setExperience(body.get("experience"));
        if (body.containsKey("khuVuc")) jd.setKhuVuc(body.get("khuVuc"));
        if (body.containsKey("status")) jd.setStatus(body.get("status"));
        jdRepository.save(jd);
        return ResponseEntity.ok(Map.of("message", "Cập nhật JD thành công"));
    }

    @DeleteMapping("/jds/{jdId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteJd(@PathVariable UUID jdId) {
        Jd jd = jdRepository.findById(jdId).orElse(null);
        if (jd == null) {
            return ResponseEntity.notFound().build();
        }
        if (applyJobRepository.existsByJd(jd) || savedJobRepository.existsByJd_JdId(jdId)) {
            jd.setStatus("CLOSED");
            jdRepository.save(jd);
            return ResponseEntity.ok(Map.of("message", "Đã đóng JD; giữ nguyên toàn bộ hồ sơ ứng tuyển"));
        }
        suggestedMatchRepository.deleteByJd(jd);
        jdRepository.delete(jd);
        return ResponseEntity.ok(Map.of("message", "Xóa JD thành công"));
    }

    @PostMapping("/seed-samples")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> seedSamples() {
        dataInitializer.seedDiverseData();
        return ResponseEntity.ok(Map.of("message", "Đã thêm dữ liệu mẫu CV và JD vào database thành công!"));
    }

    @PostMapping("/generate-demo-dataset")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> generateDemoDataset() {
        return ResponseEntity.ok(demoDatasetGenerator.generate());
    }

    @PostMapping("/reset-demo-data")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<?> resetDemoData(@RequestBody Map<String, String> body) {
        if (!"DELETE_DEMO_DATA".equals(body.get("confirmation"))) {
            return ResponseEntity.badRequest().body(Map.of("error", "Xác nhận không hợp lệ; không có dữ liệu nào bị xóa."));
        }
        Map<String, Integer> deleted = demoDataResetService.deleteDemoData();
        return ResponseEntity.ok(Map.of("deleted", deleted,
                "message", "Đã dọn dữ liệu demo/test. Dữ liệu thật được giữ lại; có thể nạp mẫu nhỏ hoặc tạo bộ test lớn khi cần."));
    }
}
