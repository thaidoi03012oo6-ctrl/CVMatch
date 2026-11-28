package com.recruitment.ai.tool;

import com.recruitment.ai.entity.Cv;
import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.repository.ApplyJobRepository;
import com.recruitment.ai.repository.CvRepository;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.repository.UserRepository;
import com.recruitment.ai.service.SearchSynonyms;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;

@Component
public class RecruitmentDatabaseTool {

    private static final Logger log = LoggerFactory.getLogger(RecruitmentDatabaseTool.class);

    private static final Set<String> WILDCARD_KEYWORDS = Set.of(
            "tat ca", "toan bo", "all", "any", "*", "viec lam", "cong viec",
            "job", "jobs", "jd", "jds", "tuyen dung", "hien tai", "dang mo",
            "ung vien", "ho so", "cv", "cvs", "danh sach", "moi nhat"
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "co", "nhung", "cac", "cai", "nao", "cho", "toi", "minh", "ban",
            "voi", "cua", "tai", "trong", "dang", "can", "tim", "muon", "xem",
            "biet", "hoi", "lam", "viec", "nay", "kia", "gi", "bao", "nhieu",
            "la", "ve", "va", "hay", "hoac", "khong", "duoc", "mot", "may",
            "o", "den", "tu", "tren", "duoi", "ngoai", "nguoi", "he", "thong",
            "du", "lieu", "tin", "chi", "tiet", "giup", "em", "anh"
    );

    public record ActiveContext(UUID userId, String role, UUID activeCvId, UUID activeJdId) {}

    private final ThreadLocal<ActiveContext> activeContextHolder = new ThreadLocal<>();

    private final JdRepository jdRepository;
    private final CvRepository cvRepository;
    private final UserRepository userRepository;
    private final ApplyJobRepository applyJobRepository;

    public RecruitmentDatabaseTool(
            JdRepository jdRepository,
            CvRepository cvRepository,
            UserRepository userRepository,
            ApplyJobRepository applyJobRepository) {
        this.jdRepository = jdRepository;
        this.cvRepository = cvRepository;
        this.userRepository = userRepository;
        this.applyJobRepository = applyJobRepository;
    }

    public void setActiveContext(String userIdStr, String role, String activeCvIdStr, String activeJdIdStr) {
        UUID userId = parseUuid(userIdStr);
        UUID activeCvId = parseUuid(activeCvIdStr);
        UUID activeJdId = parseUuid(activeJdIdStr);
        if (userId == null && activeCvId == null && activeJdId == null) {
            activeContextHolder.remove();
            return;
        }
        activeContextHolder.set(new ActiveContext(userId, role != null ? role.trim() : "", activeCvId, activeJdId));
    }

    public void clearActiveContext() {
        activeContextHolder.remove();
    }

    @Tool("Lấy thông tin chi tiết về CV chính hoặc JD chính mà người dùng ĐANG CHỌN hiện tại (kèm nội dung kỹ năng, kinh nghiệm và danh sách đơn ứng tuyển liên quan)")
    public String getActiveSelectionDetails() {
        ActiveContext ctx = activeContextHolder.get();
        if (ctx == null) {
            return "Hiện chưa có CV hoặc JD chính nào được chọn (người dùng chưa đăng nhập hoặc chưa chọn hồ sơ).";
        }
        log.info("[DatabaseTool] getActiveSelectionDetails: role={}, activeCvId={}, activeJdId={}",
                ctx.role(), ctx.activeCvId(), ctx.activeJdId());

        if (ctx.activeCvId() != null) {
            Optional<Cv> cvOpt = cvRepository.findByIdWithCandidate(ctx.activeCvId());
            if (cvOpt.isPresent()) {
                Cv cv = cvOpt.get();
                if (isAuthorizedForCv(ctx, cv)) {
                    StringBuilder sb = new StringBuilder();
                    sb.append("CV CHÍNH ĐANG CHỌN CỦA BẠN:\n");
                    sb.append("• Tiêu đề CV: ").append(asStr(cv.getCvTitle(), "CV")).append("\n");
                    sb.append("• Ứng viên: ").append(cv.getCandidate() != null ? asStr(cv.getCandidate().getFullName(), "") : "").append("\n");
                    sb.append("• Lĩnh vực: ").append(asStr(cv.getDomain(), "Đa ngành")).append("\n");
                    sb.append("• Kinh nghiệm: ").append(asStr(cv.getExperience(), "Chưa cập nhật")).append("\n");
                    sb.append("• Khu vực: ").append(asStr(cv.getKhuVuc(), "Toàn quốc")).append("\n");

                    String rawText = asStr(cv.getRawText(), "").replaceAll("\\s+", " ").trim();
                    if (rawText.length() > 1200) rawText = rawText.substring(0, 1200) + "...";
                    if (!rawText.isEmpty()) {
                        sb.append("• Nội dung tóm tắt CV: ").append(rawText).append("\n");
                    }

                    List<Object[]> apps = applyJobRepository.findApplicationsByCvIdForChatbot(cv.getCvId());
                    sb.append("• Đơn ứng tuyển đã nộp bằng CV này (").append(apps.size()).append(" đơn):\n");
                    if (apps.isEmpty()) {
                        sb.append("  (Chưa nộp đơn nào bằng CV này)\n");
                    } else {
                        for (int i = 0; i < apps.size(); i++) {
                            Object[] a = apps.get(i);
                            String score = a[3] != null ? a[3] + "%" : "Chưa chấm";
                            sb.append(String.format("  %d. %s (%s) — Trạng thái: %s — Điểm phù hợp: %s\n",
                                    i + 1, asStr(a[0], ""), asStr(a[1], ""), asStr(a[2], ""), score));
                        }
                    }
                    return sb.toString().trim();
                }
            }
        }

        if (ctx.activeJdId() != null) {
            Optional<Jd> jdOpt = jdRepository.findByIdWithRecruitment(ctx.activeJdId());
            if (jdOpt.isPresent()) {
                Jd jd = jdOpt.get();
                if (isAuthorizedForJd(ctx, jd)) {
                    StringBuilder sb = new StringBuilder();
                    sb.append("JD CHÍNH ĐANG CHỌN ĐỂ TUYỂN:\n");
                    sb.append("• Chức danh: ").append(asStr(jd.getJobTitle(), "JD")).append("\n");
                    sb.append("• Công ty: ").append(jd.getRecruitment() != null ? asStr(jd.getRecruitment().getCompanyName(), "") : "").append("\n");
                    sb.append("• Lĩnh vực: ").append(asStr(jd.getDomain(), "Đa ngành")).append("\n");
                    sb.append("• Khu vực: ").append(asStr(jd.getKhuVuc(), "Toàn quốc")).append("\n");
                    sb.append("• Mức lương: ").append(formatSalaryRange(jd.getMinSalary(), jd.getMaxSalary())).append("\n");
                    sb.append("• Kinh nghiệm yêu cầu: ").append(asStr(jd.getExperience(), "Không yêu cầu")).append("\n");
                    sb.append("• Trạng thái: ").append(asStr(jd.getStatus(), "OPEN")).append("\n");

                    String desc = asStr(jd.getDescription(), "");
                    if (desc.isEmpty()) desc = asStr(jd.getRawText(), "");
                    desc = desc.replaceAll("\\s+", " ").trim();
                    if (desc.length() > 1200) desc = desc.substring(0, 1200) + "...";
                    if (!desc.isEmpty()) {
                        sb.append("• Mô tả công việc: ").append(desc).append("\n");
                    }

                    List<Object[]> apps = applyJobRepository.findApplicationsByJdIdForChatbot(jd.getJdId());
                    sb.append("• Ứng viên đã ứng tuyển vào JD này (").append(apps.size()).append(" hồ sơ gần nhất):\n");
                    if (apps.isEmpty()) {
                        sb.append("  (Chưa có ứng viên nào nộp đơn vào vị trí này)\n");
                    } else {
                        for (int i = 0; i < apps.size(); i++) {
                            Object[] a = apps.get(i);
                            String score = a[3] != null ? a[3] + "%" : "Chưa chấm";
                            sb.append(String.format("  %d. %s (CV: %s) — Trạng thái: %s — Điểm phù hợp: %s\n",
                                    i + 1, asStr(a[0], ""), asStr(a[1], ""), asStr(a[2], ""), score));
                        }
                    }
                    return sb.toString().trim();
                }
            }
        }

        return "Hiện chưa chọn CV chính hoặc JD chính nào.";
    }

    @Tool("Tìm kiếm nhanh các việc làm phù hợp nhất với CV chính đang chọn (dành cho Ứng viên) HOẶC các ứng viên phù hợp nhất với JD chính đang chọn (dành cho Nhà tuyển dụng)")
    public String findMatchesForActiveSelection() {
        ActiveContext ctx = activeContextHolder.get();
        if (ctx == null) {
            return "Chưa có CV chính hoặc JD chính nào được chọn để đối soát.";
        }
        log.info("[DatabaseTool] findMatchesForActiveSelection: activeCvId={}, activeJdId={}", ctx.activeCvId(), ctx.activeJdId());

        if (ctx.activeCvId() != null) {
            Optional<Cv> cvOpt = cvRepository.findByIdWithCandidate(ctx.activeCvId());
            if (cvOpt.isPresent() && isAuthorizedForCv(ctx, cvOpt.get())) {
                Cv cv = cvOpt.get();
                List<Object[]> matches = Collections.emptyList();
                if (cv.getVector() != null && !cv.getVector().isBlank()) {
                    try {
                        matches = jdRepository.findTopKJdsByVectorSimilarity(cv.getVector(), 6, null);
                    } catch (Exception e) {
                        log.warn("[DatabaseTool] Vector JD match failed: {}", e.getMessage());
                    }
                }
                if (!matches.isEmpty()) {
                    StringBuilder sb = new StringBuilder("Top việc làm phù hợp nhất với CV chính '" + asStr(cv.getCvTitle(), "CV") + "':\n");
                    for (int i = 0; i < matches.size(); i++) {
                        Object[] r = matches.get(i);
                        double sim = r[5] != null ? Math.max(0.0, Math.min(100.0, ((Number) r[5]).doubleValue() * 100.0)) : 0.0;
                        String summary = asStr(r[4], "").replaceAll("\\s+", " ").trim();
                        if (summary.length() > 160) summary = summary.substring(0, 160) + "...";
                        sb.append(String.format("%d. %s — %s (Ngành: %s | Độ tương đồng ngữ nghĩa: %.0f%%)\n",
                                i + 1, asStr(r[1], ""), asStr(r[2], ""), asStr(r[3], "Đa ngành"), sim));
                        if (!summary.isEmpty()) sb.append("   • Tóm tắt: ").append(summary).append("\n");
                    }
                    return sb.toString().trim();
                }
                String fallbackKw = !asStr(cv.getDomain(), "").isEmpty() ? cv.getDomain() : cv.getCvTitle();
                return "Việc làm gợi ý theo CV chính '" + asStr(cv.getCvTitle(), "CV") + "':\n"
                        + searchOpenJobs(fallbackKw, "");
            }
        }

        if (ctx.activeJdId() != null) {
            Optional<Jd> jdOpt = jdRepository.findByIdWithRecruitment(ctx.activeJdId());
            if (jdOpt.isPresent() && isAuthorizedForJd(ctx, jdOpt.get())) {
                Jd jd = jdOpt.get();
                List<Object[]> matches = Collections.emptyList();
                if (jd.getVector() != null && !jd.getVector().isBlank()) {
                    try {
                        matches = cvRepository.findTopKCvsByVectorSimilarity(jd.getVector(), 6, null);
                    } catch (Exception e) {
                        log.warn("[DatabaseTool] Vector CV match failed: {}", e.getMessage());
                    }
                }
                if (!matches.isEmpty()) {
                    StringBuilder sb = new StringBuilder("Top hồ sơ ứng viên phù hợp nhất với JD chính '" + asStr(jd.getJobTitle(), "JD") + "':\n");
                    for (int i = 0; i < matches.size(); i++) {
                        Object[] r = matches.get(i);
                        double sim = r[5] != null ? Math.max(0.0, Math.min(100.0, ((Number) r[5]).doubleValue() * 100.0)) : 0.0;
                        String summary = asStr(r[4], "").replaceAll("\\s+", " ").trim();
                        if (summary.length() > 160) summary = summary.substring(0, 160) + "...";
                        sb.append(String.format("%d. %s — Ứng viên: %s (Ngành: %s | Độ tương đồng: %.0f%%)\n",
                                i + 1, asStr(r[1], ""), asStr(r[2], ""), asStr(r[3], "Chung"), sim));
                        if (!summary.isEmpty()) sb.append("   • Tóm tắt: ").append(summary).append("\n");
                    }
                    return sb.toString().trim();
                }
                String fallbackKw = !asStr(jd.getDomain(), "").isEmpty() ? jd.getDomain() : jd.getJobTitle();
                return "Ứng viên gợi ý theo JD chính '" + asStr(jd.getJobTitle(), "JD") + "':\n"
                        + searchCandidates(fallbackKw, "");
            }
        }

        return "Chưa xác định được CV hoặc JD chính để gợi ý.";
    }

    @Tool("Tìm kiếm danh sách tin tuyển dụng (JD) đang mở trong database theo từ khóa vị trí, kỹ năng, công ty hoặc địa điểm làm việc")
    public String searchOpenJobs(
            @P("Từ khóa công việc (ví dụ: 'Java', 'Frontend', 'Kế toán', 'Marketing', hoặc '' để xem các việc làm đang mở mới nhất)") String keyword,
            @P("Khu vực làm việc (ví dụ: 'Hà Nội', 'TP.HCM', 'Đà Nẵng') hoặc bỏ trống nếu không giới hạn") String location) {
        log.info("[DatabaseTool] searchOpenJobs: keyword='{}', location='{}'", keyword, location);

        String keywordsPipe = buildKeywordsPipe(keyword, true);
        String locationsPipe = buildLocationsPipe(location);

        List<Object[]> rows = jdRepository.searchOpenJobsForChatbot(keywordsPipe, locationsPipe, 6);
        if (rows.isEmpty() && keywordsPipe != null && !keywordsPipe.isEmpty()) {
            String splitPipe = buildSplitTokensPipe(keyword);
            if (!splitPipe.isEmpty() && !splitPipe.equals(keywordsPipe)) {
                rows = jdRepository.searchOpenJobsForChatbot(splitPipe, locationsPipe, 6);
            }
        }
        if (rows.isEmpty() && locationsPipe != null && !locationsPipe.isEmpty()) {
            rows = jdRepository.searchOpenJobsForChatbot(keywordsPipe, null, 6);
        }
        if (rows.isEmpty()) {
            rows = jdRepository.searchOpenJobsForChatbot(null, null, 5);
            if (rows.isEmpty()) {
                return "Hiện tại trong hệ thống chưa có tin tuyển dụng đang mở nào.";
            }
            return "Không tìm thấy việc làm khớp chính xác với '" + safe(keyword) + "'. Dưới đây là các tin tuyển dụng đang mở mới nhất trong hệ thống:\n"
                    + formatOpenJobRows(rows);
        }

        return "Tìm thấy " + rows.size() + " tin tuyển dụng phù hợp:\n" + formatOpenJobRows(rows);
    }

    @Tool("Tìm kiếm hồ sơ ứng viên (CV) trong hệ thống theo kỹ năng hoặc lĩnh vực")
    public String searchCandidates(
            @P("Kỹ năng hoặc từ khóa ứng viên (ví dụ: 'React', 'Python', 'Kế toán', hoặc '' để xem mới nhất)") String skillOrKeyword,
            @P("Lĩnh vực chuyên môn (nếu có)") String domain) {
        log.info("[DatabaseTool] searchCandidates: skillOrKeyword='{}', domain='{}'", skillOrKeyword, domain);

        String keywordsPipe = buildKeywordsPipe(skillOrKeyword, true);
        String dom = (domain != null && !isWildcard(domain)) ? domain.trim() : null;

        List<Object[]> rows = cvRepository.searchActiveCvsForChatbot(keywordsPipe, dom, 6);
        if (rows.isEmpty() && keywordsPipe != null && !keywordsPipe.isEmpty()) {
            String splitPipe = buildSplitTokensPipe(skillOrKeyword);
            if (!splitPipe.isEmpty()) {
                rows = cvRepository.searchActiveCvsForChatbot(splitPipe, dom, 6);
            }
        }
        if (rows.isEmpty()) {
            return "Không tìm thấy hồ sơ ứng viên nào phù hợp với yêu cầu '" + safe(skillOrKeyword) + "'.";
        }

        StringBuilder sb = new StringBuilder("Tìm thấy " + rows.size() + " ứng viên phù hợp:\n");
        for (int i = 0; i < rows.size(); i++) {
            Object[] r = rows.get(i);
            String title = asStr(r[1], "CV");
            String fullName = asStr(r[2], "Ứng viên");
            String cvDomain = asStr(r[3], "Chung");
            String exp = asStr(r[4], "Chưa cập nhật");
            String kv = asStr(r[5], "Toàn quốc");
            String summary = asStr(r[6], "").replaceAll("\\s+", " ").trim();
            if (summary.length() > 160) summary = summary.substring(0, 160) + "...";

            sb.append(i + 1).append(". ").append(title).append(" (Họ tên: ").append(fullName).append(")\n")
              .append("   • Lĩnh vực: ").append(cvDomain)
              .append(" | Kinh nghiệm: ").append(exp)
              .append(" | Khu vực: ").append(kv).append("\n");
            if (!summary.isEmpty()) sb.append("   • Tóm tắt: ").append(summary).append("\n");
        }
        return sb.toString().trim();
    }

    @Tool("Lấy thống kê số lượng dữ liệu tuyển dụng trong hệ thống (tổng JD, JD đang mở, tổng CV, người dùng, hồ sơ ứng tuyển)")
    public String getSystemRecruitmentStatistics() {
        long totalUsers = userRepository.count();
        long activeCvs = cvRepository.countActiveCvs();
        long openJds = jdRepository.countActiveOpenJds();
        long totalJds = jdRepository.count();
        long totalApps = applyJobRepository.count();

        return String.format("""
            Thống kê hệ thống SmartRecruit AI:
            • Tổng số người dùng: %,d
            • Tin tuyển dụng (JD): %,d đang mở / %,d tổng số
            • Hồ sơ ứng viên (CV) hoạt động: %,d
            • Tổng số đơn ứng tuyển đã nộp: %,d
            """, totalUsers, openJds, totalJds, activeCvs, totalApps).trim();
    }

    // ===== HELPERS =====

    private boolean isAuthorizedForCv(ActiveContext ctx, Cv cv) {
        if (ctx.userId() == null) return false;
        if (ctx.role().contains("ADMIN")) return true;
        return cv.getCandidate() != null && ctx.userId().equals(cv.getCandidate().getUserId());
    }

    private boolean isAuthorizedForJd(ActiveContext ctx, Jd jd) {
        if (ctx.userId() == null) return false;
        if (ctx.role().contains("ADMIN")) return true;
        return jd.getRecruitment() != null && ctx.userId().equals(jd.getRecruitment().getUserId());
    }

    private String formatOpenJobRows(List<Object[]> rows) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            Object[] r = rows.get(i);
            String title = asStr(r[1], "Vị trí");
            String company = asStr(r[2], "Công ty");
            String domain = asStr(r[4], "Đa ngành");
            String location = asStr(r[5], "Toàn quốc");
            String salary = formatSalaryRange(r[6], r[7]);
            String exp = asStr(r[8], "Không yêu cầu");
            String deadline = r[11] != null ? r[11].toString() : "Không giới hạn";
            String desc = asStr(r[12], "").replaceAll("\\s+", " ").trim();
            if (desc.length() > 140) desc = desc.substring(0, 140) + "...";

            sb.append(i + 1).append(". ").append(title).append(" (").append(company).append(")\n")
              .append("   • Lĩnh vực: ").append(domain).append(" | Khu vực: ").append(location).append("\n")
              .append("   • Lương: ").append(salary).append(" | Kinh nghiệm: ").append(exp)
              .append(" | Hạn nộp: ").append(deadline).append("\n");
            if (!desc.isEmpty()) sb.append("   • Mô tả: ").append(desc).append("\n");
        }
        return sb.toString().trim();
    }

    private String formatSalaryRange(Object minObj, Object maxObj) {
        if (minObj == null && maxObj == null) return "Thỏa thuận";
        long min = minObj != null ? ((Number) minObj).longValue() : 0L;
        long max = maxObj != null ? ((Number) maxObj).longValue() : 0L;
        if (min <= 0 && max <= 0) return "Thỏa thuận";
        return String.format("%,d - %,d VNĐ", min, max);
    }

    private UUID parseUuid(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return UUID.fromString(s.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean isWildcard(String input) {
        if (input == null || input.isBlank()) return true;
        String norm = normalize(input);
        return norm.isEmpty() || WILDCARD_KEYWORDS.contains(norm);
    }

    private String buildKeywordsPipe(String keyword, boolean expandSynonyms) {
        if (isWildcard(keyword)) return null;
        String clean = keyword.trim();
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        terms.add(clean);
        if (expandSynonyms) terms.addAll(SearchSynonyms.expand(clean));
        return String.join("|", terms);
    }

    private String buildSplitTokensPipe(String keyword) {
        if (keyword == null || keyword.isBlank()) return "";
        String[] parts = keyword.trim().split("[\\s,;]+");
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        for (String p : parts) {
            String trimmed = p.trim();
            String norm = normalize(trimmed);
            if (trimmed.length() >= 2 && !WILDCARD_KEYWORDS.contains(norm) && !STOP_WORDS.contains(norm)) {
                tokens.add(trimmed);
                tokens.addAll(SearchSynonyms.expand(trimmed));
            }
        }
        return String.join("|", tokens);
    }

    private String buildLocationsPipe(String location) {
        if (location == null || location.isBlank() || isWildcard(location)) return null;
        String raw = location.trim();
        String norm = normalize(raw);
        LinkedHashSet<String> locs = new LinkedHashSet<>();
        locs.add(raw);
        if (norm.contains("hcm") || norm.contains("ho chi minh") || norm.contains("sai gon")) {
            locs.add("Hồ Chí Minh"); locs.add("Ho Chi Minh"); locs.add("HCM");
        } else if (norm.equals("hn") || norm.contains("ha noi")) {
            locs.add("Hà Nội"); locs.add("Ha Noi");
        } else if (norm.contains("da nang")) {
            locs.add("Đà Nẵng"); locs.add("Da Nang");
        }
        return String.join("|", locs);
    }

    private static String normalize(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9]+", " ").trim();
    }

    private String asStr(Object obj, String fallback) {
        if (obj == null) return fallback;
        String s = obj.toString().trim();
        return s.isEmpty() ? fallback : s;
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
