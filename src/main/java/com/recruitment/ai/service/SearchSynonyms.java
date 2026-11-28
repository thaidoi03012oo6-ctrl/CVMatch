package com.recruitment.ai.service;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Small, explicit Vietnamese/English job-title vocabulary used by literal search. */
public final class SearchSynonyms {
    private static final Map<String, List<String>> TERMS = Map.ofEntries(
            Map.entry("ky su phan mem", List.of("kỹ sư phần mềm", "software engineer", "software developer")),
            Map.entry("software engineer", List.of("kỹ sư phần mềm", "ky su phan mem", "software developer")),
            Map.entry("tai xe", List.of("tài xế", "driver")), Map.entry("driver", List.of("tài xế", "tai xe")),
            Map.entry("kien truc su", List.of("kiến trúc sư", "architect")), Map.entry("architect", List.of("kiến trúc sư", "kien truc su")),
            Map.entry("ke toan", List.of("kế toán", "accountant", "accounting")), Map.entry("accountant", List.of("kế toán", "ke toan")),
            Map.entry("kiem thu phan mem", List.of("kiểm thử phần mềm", "software tester", "qa tester")),
            Map.entry("software tester", List.of("kiểm thử phần mềm", "kiem thu phan mem", "qa tester")),
            Map.entry("nhan vien kho", List.of("nhân viên kho", "warehouse worker", "warehouse")),
            Map.entry("warehouse", List.of("nhân viên kho", "nhan vien kho")),
            Map.entry("nhan vien ban hang", List.of("nhân viên bán hàng", "sales representative", "sales")),
            Map.entry("sales", List.of("nhân viên bán hàng", "nhan vien ban hang")),
            Map.entry("cong nhan lap rap", List.of("công nhân lắp ráp", "assembly worker")),
            Map.entry("assembly worker", List.of("công nhân lắp ráp", "cong nhan lap rap"))
    );

    private SearchSynonyms() {}

    public static List<String> expand(String query) {
        if (query == null || query.isBlank()) return List.of();
        String key = normalize(query);
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        terms.add(query.trim());
        TERMS.forEach((phrase, aliases) -> {
            if (key.contains(phrase)) terms.addAll(aliases);
        });
        return List.copyOf(terms);
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replaceAll("[^a-z0-9]+", " ").trim();
    }
}
