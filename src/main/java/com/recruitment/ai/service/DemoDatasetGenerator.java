package com.recruitment.ai.service;

import com.recruitment.ai.entity.ApplyJob;
import com.recruitment.ai.entity.Candidate;
import com.recruitment.ai.entity.Cv;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.Recruitment;
import com.recruitment.ai.repository.ApplyJobRepository;
import com.recruitment.ai.repository.CandidateRepository;
import com.recruitment.ai.repository.CvRepository;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.repository.RecruitmentRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;
import java.util.*;

@Service
public class DemoDatasetGenerator {
    private record JobType(String title, String group, String industry, List<String> skills) {}

    private static final List<JobType> JOB_TYPES = List.of(
            new JobType("Java Developer", "Phần mềm", "Công nghệ", List.of("Java", "Spring Boot", "SQL", "REST API")),
            new JobType("Nhân viên kiểm thử phần mềm", "Kiểm thử", "Công nghệ", List.of("Kiểm thử", "Test case", "SQL", "Agile")),
            new JobType("Kế toán nội bộ", "Kế toán", "Công nghệ", List.of("Kế toán", "Excel", "Thuế", "Đối soát")),
            new JobType("Công nhân lắp ráp", "Sản xuất", "Nhà máy", List.of("Lắp ráp", "An toàn", "Kiểm tra chất lượng", "Dụng cụ cơ khí")),
            new JobType("Kỹ thuật viên bảo trì", "Bảo trì", "Nhà máy", List.of("Bảo trì", "Điện", "An toàn", "Chẩn đoán lỗi")),
            new JobType("Nhân viên kiểm soát chất lượng", "Kiểm soát chất lượng", "Nhà máy", List.of("Kiểm tra chất lượng", "ISO", "Excel", "Đo kiểm")),
            new JobType("Kỹ sư hiện trường", "Kỹ thuật xây dựng", "Xây dựng", List.of("AutoCAD", "Xây dựng", "Đọc bản vẽ", "An toàn")),
            new JobType("Kiến trúc sư", "Kiến trúc", "Xây dựng", List.of("AutoCAD", "Revit", "Thiết kế", "Đọc bản vẽ")),
            new JobType("Nhân viên dự toán", "Dự toán", "Xây dựng", List.of("Excel", "Dự toán", "Đọc bản vẽ", "Bóc tách khối lượng")),
            new JobType("Tài xế giao nhận", "Vận tải", "Vận tải", List.of("Lái xe", "Giấy phép lái xe", "An toàn", "Định tuyến")),
            new JobType("Nhân viên kho", "Kho vận", "Vận tải", List.of("Kho vận", "Tồn kho", "Excel", "Logistics")),
            new JobType("Điều phối vận tải", "Điều phối", "Vận tải", List.of("Logistics", "Lập kế hoạch", "Excel", "Giao tiếp")),
            new JobType("Công nhân đóng gói", "Sản xuất thực phẩm", "Thực phẩm", List.of("Đóng gói", "An toàn thực phẩm", "Kiểm tra chất lượng", "Làm việc theo ca")),
            new JobType("Nhân viên bán hàng", "Kinh doanh", "Thực phẩm", List.of("Bán hàng", "Chăm sóc khách hàng", "Giao tiếp", "CRM")),
            new JobType("Thu ngân", "Bán lẻ", "Bán lẻ", List.of("Thu ngân", "POS", "Chăm sóc khách hàng", "Excel")),
            new JobType("Quản lý cửa hàng", "Quản lý bán lẻ", "Bán lẻ", List.of("Bán lẻ", "Tồn kho", "Bán hàng", "Lãnh đạo"))
    );
    private static final Map<String, List<String>> INDUSTRY_ROLES = Map.of(
            "Công nghệ", List.of("Phần mềm", "Kiểm thử", "Kế toán"),
            "Nhà máy", List.of("Sản xuất", "Bảo trì", "Kiểm soát chất lượng"),
            "Xây dựng", List.of("Kỹ thuật xây dựng", "Kiến trúc", "Dự toán"),
            "Vận tải", List.of("Vận tải", "Kho vận", "Điều phối"),
            "Thực phẩm", List.of("Sản xuất thực phẩm", "Kinh doanh", "Kho vận"),
            "Bán lẻ", List.of("Bán lẻ", "Kinh doanh", "Quản lý bán lẻ")
    );
    private static final List<String> COMPANIES = List.of(
            "Sao Việt", "Minh Phát", "An Bình", "Đại Tín", "Thành Công", "Hải Đăng", "Tân Tiến", "Phú Gia", "Hưng Thịnh", "Bảo Long",
            "Nam Việt", "Đông Dương", "Việt Thành", "Phương Nam", "Tâm An", "Hoàng Gia", "Trường Sơn", "Đại Nam", "Hòa Bình", "Thịnh Vượng",
            "Á Châu", "Vạn Phúc", "Gia Hưng", "Thiên Phú", "Long Hải", "Kim Ngân", "Đất Việt", "Thành Đạt", "Bình Minh", "Việt Á"
    );
    private static final List<String> INDUSTRIES = List.of("Công nghệ", "Nhà máy", "Xây dựng", "Vận tải", "Thực phẩm", "Bán lẻ");
    private static final List<String> CITIES = List.of("Hà Nội", "TP. Hồ Chí Minh", "Đà Nẵng", "Cần Thơ", "Hải Phòng");

    private final RecruitmentRepository recruitmentRepository;
    private final CandidateRepository candidateRepository;
    private final JdRepository jdRepository;
    private final CvRepository cvRepository;
    private final ApplyJobRepository applyJobRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDatasetGenerator(RecruitmentRepository recruitmentRepository, CandidateRepository candidateRepository,
            JdRepository jdRepository, CvRepository cvRepository, ApplyJobRepository applyJobRepository,
            PasswordEncoder passwordEncoder) {
        this.recruitmentRepository = recruitmentRepository;
        this.candidateRepository = candidateRepository;
        this.jdRepository = jdRepository;
        this.cvRepository = cvRepository;
        this.applyJobRepository = applyJobRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Idempotently adds a separate, explicitly requested demo dataset. It never deletes existing records. */
    @Transactional
    public Map<String, Object> generate() {
        String encodedPassword = passwordEncoder.encode("demo123");
        List<Recruitment> companies = createCompanies(encodedPassword);
        List<Jd> jobs = createJobs(companies);
        List<Candidate> candidates = createCandidates(encodedPassword);
        List<Cv> cvs = createCvs(candidates);
        int applicationsAdded = createApplications(candidates, cvs, jobs);
        return Map.of("companies", companies.size(), "jds", jobs.size(), "candidates", candidates.size(),
                "cvs", cvs.size(), "applicationsAdded", applicationsAdded,
                "recruiterEmailPattern", "demo-recruiter-01@demo.local … demo-recruiter-30@demo.local",
                "candidateEmailPattern", "demo-candidate-0001@demo.local … demo-candidate-1000@demo.local",
                "password", "demo123", "note", "Dữ liệu demo được gắn cờ; điểm dùng đối chiếu từ khóa có giải thích, không gọi AI và không phải điểm tuyển dụng thật.");
    }

    private List<Recruitment> createCompanies(String password) {
        List<Recruitment> result = new ArrayList<>();
        for (int i = 0; i < COMPANIES.size(); i++) {
            final int companyIndex = i;
            String email = String.format(Locale.ROOT, "demo-recruiter-%02d@demo.local", companyIndex + 1);
            Recruitment company = recruitmentRepository.findByEmail(email).orElseGet(() -> {
                Recruitment created = new Recruitment();
                created.setEmail(email);
                created.setPassword(password);
                created.setRole("ROLE_RECRUITMENT");
                created.setCompanyName(COMPANIES.get(companyIndex));
                created.setIndustry(INDUSTRIES.get(companyIndex % INDUSTRIES.size()));
                created.setAddress(CITIES.get(companyIndex % CITIES.size()));
                created.setContactName("Bộ phận tuyển dụng");
                created.setCreatedAt(Instant.now().minusSeconds((500L + companyIndex) * 86_400));
                created.setUpdatedAt(Instant.now());
                return recruitmentRepository.save(created);
            });
            if (company.getIndustry() == null) {
                company.setIndustry(INDUSTRIES.get(i % INDUSTRIES.size()));
                recruitmentRepository.save(company);
            }
            result.add(company);
        }
        return result;
    }

    private List<Jd> createJobs(List<Recruitment> companies) {
        Map<UUID, Map<String, Jd>> existing = new HashMap<>();
        for (Recruitment company : companies) {
            Map<String, Jd> byTitle = new HashMap<>();
            for (Jd jd : jdRepository.findByRecruitment(company)) byTitle.put(jd.getJobTitle(), jd);
            existing.put(company.getUserId(), byTitle);
        }
        List<Jd> result = new ArrayList<>(200);
        for (int i = 0; i < 200; i++) {
            Recruitment company = companies.get(i % companies.size());
            List<String> groups = INDUSTRY_ROLES.get(company.getIndustry());
            String group = groups.get((i / companies.size()) % groups.size());
            JobType type = JOB_TYPES.stream().filter(item -> item.group().equals(group)).findFirst().orElseThrow();
            String title = String.format(Locale.ROOT, "%s · Demo %03d", type.title(), i + 1);
            Jd jd = existing.get(company.getUserId()).get(title);
            if (jd == null) {
                jd = new Jd();
                jd.setRecruitment(company);
                jd.setJobTitle(title);
                jd.setDomain(type.group());
                jd.setDescription("Vị trí: " + type.title() + "\nNhóm nghề: " + type.group()
                        + "\nNgành công ty: " + company.getIndustry() + "\nYÊU CẦU: " + String.join(", ", type.skills())
                        + "\nTrách nhiệm và kinh nghiệm sẽ được trao đổi theo từng ứng viên.");
                jd.setRawText(jd.getDescription());
                jd.setStatus("OPEN");
                jd.setDeadline(LocalDate.now().plusDays(30 + i % 30));
                jd.setMinSalary(BigDecimal.valueOf(10_000_000L + (i % 12) * 1_500_000L));
                jd.setMaxSalary(BigDecimal.valueOf(20_000_000L + (i % 12) * 2_000_000L));
                jd.setExperience(i % 3 == 0 ? "Chưa yêu cầu" : (1 + i % 5) + " năm");
                jd.setSeniority(List.of("Intern", "Junior", "Middle", "Senior").get(i % 4));
                jd.setWorkType(List.of("Tại chỗ", "Kết hợp", "Từ xa").get(i % 3));
                jd.setWorkSchedule(type.group().contains("Sản xuất") ? "Ca xoay" : "Giờ hành chính");
                jd.setKhuVuc(CITIES.get(i % CITIES.size()));
                jd.setMetaData("{\"demo\":true,\"requiredSkills\":" + jsonArray(type.skills()) + "}");
                jd.setCreatedAt(Instant.now().minusSeconds((long) (200 - i) * 3600));
                jd = jdRepository.save(jd);
                existing.get(company.getUserId()).put(title, jd);
            }
            result.add(jd);
        }
        return result;
    }

    private List<Candidate> createCandidates(String password) {
        List<Candidate> result = new ArrayList<>(1000);
        for (int i = 0; i < 1000; i++) {
            final int number = i + 1;
            String email = String.format(Locale.ROOT, "demo-candidate-%04d@demo.local", number);
            Candidate candidate = candidateRepository.findByEmail(email).orElseGet(() -> {
                Candidate created = new Candidate();
                created.setEmail(email);
                created.setPassword(password);
                created.setRole("ROLE_CANDIDATE");
                created.setFullName(String.format(Locale.ROOT, "Ứng viên Demo %04d", number));
                created.setAddress(CITIES.get(number % CITIES.size()));
                created.setStatus("ACTIVE");
                created.setCreatedAt(Instant.now().minusSeconds((400L + number % 300) * 86_400));
                created.setUpdatedAt(Instant.now());
                return candidateRepository.save(created);
            });
            result.add(candidate);
        }
        return result;
    }

    private List<Cv> createCvs(List<Candidate> candidates) {
        List<Cv> result = new ArrayList<>(candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            Candidate candidate = candidates.get(i);
            JobType type = JOB_TYPES.get(i % JOB_TYPES.size());
            String title = "CV Demo · " + type.title();
            Cv cv = cvRepository.findByCandidate(candidate).stream().filter(item -> title.equals(item.getCvTitle())).findFirst().orElse(null);
            if (cv == null) {
                List<String> candidateSkills = new ArrayList<>(type.skills().subList(0, 3));
                candidateSkills.add(JOB_TYPES.get((i % JOB_TYPES.size() + 1) % JOB_TYPES.size()).skills().get(0));
                String text = "HỒ SƠ ỨNG VIÊN: " + candidate.getFullName() + "\nEmail: " + candidate.getEmail()
                        + "\nVị trí nghề nghiệp: " + type.title() + "\nNhóm nghề: " + type.group()
                        + "\nKinh nghiệm: " + (1 + i % 8) + " năm\nKỹ năng: " + String.join(", ", candidateSkills)
                        + "\nHọc vấn: " + (i % 2 == 0 ? "Cao đẳng" : "Đại học") + " phù hợp lĩnh vực.\nDự án và kết quả: hoàn thành nhiệm vụ theo quy trình an toàn, chất lượng.";
                cv = new Cv();
                cv.setCandidate(candidate);
                cv.setCvTitle(title);
                cv.setDomain(type.group());
                cv.setExperience((1 + i % 8) + " năm");
                cv.setKhuVuc(CITIES.get(i % CITIES.size()));
                cv.setFileUrl("demo-generated-no-file");
                cv.setRawText(text);
                cv.setMetaData("{\"demo\":true,\"skills\":" + jsonArray(candidateSkills) + "}");
                cv.setCreatedAt(Instant.now().minusSeconds((365L + i % 300) * 86_400));
                cv = cvRepository.save(cv);
            }
            result.add(cv);
        }
        return result;
    }

    private int createApplications(List<Candidate> candidates, List<Cv> cvs, List<Jd> jobs) {
        List<ApplyJob> batch = new ArrayList<>(5000);
        int added = 0;
        for (int candidateIndex = 0; candidateIndex < candidates.size(); candidateIndex++) {
            int typeIndex = candidateIndex % JOB_TYPES.size();
            Cv cv = cvs.get(candidateIndex);
            for (int slot = 0; slot < 5; slot++) {
                int targetType = slot < 4 ? typeIndex : (typeIndex + 1) % JOB_TYPES.size();
                int ordinalForType = (candidateIndex / JOB_TYPES.size() + slot) % 10;
                int jobIndex = targetType + ordinalForType * JOB_TYPES.size();
                if (jobIndex >= jobs.size()) jobIndex = targetType;
                Jd jd = jobs.get(jobIndex);
                if (applyJobRepository.findByCandidateIdAndJdId(candidates.get(candidateIndex).getUserId(), jd.getJdId()).isPresent()) continue;
                JobType requirements = JOB_TYPES.stream().filter(item -> jd.getDomain().equals(item.group())
                        && jd.getJobTitle().startsWith(item.title())).findFirst().orElse(JOB_TYPES.get(targetType));
                List<String> matched = requirements.skills().stream().filter(skill -> cv.getRawText().toLowerCase(Locale.ROOT).contains(skill.toLowerCase(Locale.ROOT))).toList();
                int score = Math.round(100f * matched.size() / requirements.skills().size());
                List<String> missing = requirements.skills().stream().filter(skill -> !matched.contains(skill)).toList();
                ApplyJob apply = new ApplyJob();
                apply.setCandidateId(candidates.get(candidateIndex).getUserId());
                apply.setCv(cv);
                apply.setJd(jd);
                apply.setCvTitleSnapshot(cv.getCvTitle());
                apply.setCvTextSnapshot(cv.getRawText());
                apply.setCvFileUrlSnapshot(cv.getFileUrl());
                apply.setCvMetadataSnapshot(cv.getMetaData());
                apply.setMatchScore(BigDecimal.valueOf(score));
                apply.setEvaluationReason("Điểm giả lập (demo) · đối chiếu từ khóa: " + matched.size() + "/" + requirements.skills().size() + " tiêu chí. Đây không phải đánh giá AI.");
                apply.setEvaluationGaps(String.join(", ", missing));
                apply.setEvaluationRecommendations("Nhà tuyển dụng xác minh trực tiếp các kỹ năng còn thiếu.");
                apply.setEvaluatedAt(null);
                Instant now = Instant.now();
                long jobAgeSeconds = Math.max(0, Duration.between(jd.getCreatedAt(), now).getSeconds());
                long offset = jobAgeSeconds * ((candidateIndex * 5L + slot) % 1000) / 1000;
                apply.setApplyTime(jd.getCreatedAt().plusSeconds(offset));
                apply.setStatus(List.of("PENDING", "REVIEWING", "INTERVIEW", "PROBATION", "HIRED", "REJECTED").get((candidateIndex + slot) % 6));
                apply.setDemoData(true);
                batch.add(apply);
                added++;
            }
        }
        applyJobRepository.saveAll(batch);
        return added;
    }

    private String jsonArray(List<String> values) {
        return "[" + values.stream().map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"").reduce((a, b) -> a + "," + b).orElse("") + "]";
    }
}
