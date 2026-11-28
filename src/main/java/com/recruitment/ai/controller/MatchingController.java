package com.recruitment.ai.controller;

import com.recruitment.ai.dto.response.JdMatchEvaluationDto;
import com.recruitment.ai.dto.response.MatchEvaluationDto;
import com.recruitment.ai.service.MatchingService;
import com.recruitment.ai.service.MatchingService.CvVectorItem;
import com.recruitment.ai.repository.JdRepository;
import com.recruitment.ai.repository.CvRepository;
import org.springframework.security.core.Authentication;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/matching")
public class MatchingController {

    private final MatchingService matchingService;
    private final JdRepository jdRepository;
    private final CvRepository cvRepository;

    public MatchingController(MatchingService matchingService, JdRepository jdRepository, CvRepository cvRepository) {
        this.matchingService = matchingService;
        this.jdRepository = jdRepository;
        this.cvRepository = cvRepository;
    }

    @GetMapping("/jd/{jdId}")
    @PreAuthorize("hasAnyRole('RECRUITMENT', 'ADMIN')")
    public ResponseEntity<List<MatchEvaluationDto>> matchCvsForJob(
            @PathVariable UUID jdId,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String domain,
            Authentication auth) {
        var jd = jdRepository.findById(jdId).orElse(null);
        if (jd == null) return ResponseEntity.notFound().build();
        if (auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))
                && !jd.getRecruitment().getUserId().toString().equals(auth.getName())) {
            return ResponseEntity.status(403).build();
        }
        return ResponseEntity.ok(matchingService.matchCvsForJd(jdId, topK, domain));
    }

    @GetMapping("/search-cvs")
    @PreAuthorize("hasAnyRole('RECRUITMENT', 'ADMIN')")
    public ResponseEntity<List<CvVectorItem>> searchCvsByKeyword(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "10") int topK,
            @RequestParam(required = false) String domain,
            Authentication auth) {
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        UUID recruiterId = isAdmin ? null : UUID.fromString(auth.getName());
        return ResponseEntity.ok(matchingService.searchCvsByKeyword(keyword, topK, domain, recruiterId));
    }

    @GetMapping("/cv/{cvId}")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN')")
    public ResponseEntity<List<JdMatchEvaluationDto>> matchJdsForCv(
            @PathVariable UUID cvId,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String domain,
            Authentication auth) {
        var cv = cvRepository.findById(cvId).orElse(null);
        if (cv == null) return ResponseEntity.notFound().build();
        if (!cv.getCandidate().getUserId().toString().equals(auth.getName())
                && auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            return ResponseEntity.status(403).build();
        }
        return ResponseEntity.ok(matchingService.matchJdsForCv(cvId, topK, domain));
    }
}
