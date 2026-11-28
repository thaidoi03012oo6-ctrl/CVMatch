package com.recruitment.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruitment.ai.entity.*;
import com.recruitment.ai.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class DemoDataResetService {
    private final CandidateRepository candidateRepository;
    private final RecruitmentRepository recruitmentRepository;
    private final CvRepository cvRepository;
    private final JdRepository jdRepository;
    private final ApplyJobRepository applyJobRepository;
    private final SuggestedMatchRepository suggestedMatchRepository;
    private final SavedJobRepository savedJobRepository;
    private final ObjectMapper objectMapper;

    public DemoDataResetService(CandidateRepository candidateRepository, RecruitmentRepository recruitmentRepository,
            CvRepository cvRepository, JdRepository jdRepository, ApplyJobRepository applyJobRepository,
            SuggestedMatchRepository suggestedMatchRepository, SavedJobRepository savedJobRepository,
            ObjectMapper objectMapper) {
        this.candidateRepository = candidateRepository;
        this.recruitmentRepository = recruitmentRepository;
        this.cvRepository = cvRepository;
        this.jdRepository = jdRepository;
        this.applyJobRepository = applyJobRepository;
        this.suggestedMatchRepository = suggestedMatchRepository;
        this.savedJobRepository = savedJobRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Integer> deleteDemoData() {
        List<Candidate> demoCandidates = candidateRepository.findAll().stream()
                .filter(candidate -> isDemoAccount(candidate.getEmail())).toList();
        Set<UUID> demoCandidateIds = demoCandidates.stream().map(Candidate::getUserId).collect(Collectors.toSet());

        List<Recruitment> demoRecruiters = recruitmentRepository.findAll().stream()
                .filter(recruiter -> isDemoCompany(recruiter.getEmail())).toList();
        Set<UUID> demoRecruiterIds = demoRecruiters.stream().map(Recruitment::getUserId).collect(Collectors.toSet());

        List<Cv> demoCvs = cvRepository.findAll().stream()
                .filter(cv -> demoCandidateIds.contains(cv.getCandidate().getUserId()) && hasDemoMarker(cv.getMetaData())).toList();
        Set<UUID> demoCvIds = demoCvs.stream().map(Cv::getCvId).collect(Collectors.toSet());

        List<Jd> demoJds = jdRepository.findAll().stream()
                .filter(jd -> demoRecruiterIds.contains(jd.getRecruitment().getUserId()) || hasDemoMarker(jd.getMetaData())).toList();
        Set<UUID> demoJdIds = demoJds.stream().map(Jd::getJdId).collect(Collectors.toSet());

        List<ApplyJob> demoApplications = applyJobRepository.findAll().stream()
                .filter(application -> application.isDemoData()
                        || demoCandidateIds.contains(application.getCv().getCandidate().getUserId())
                        || demoCvIds.contains(application.getCv().getCvId()))
                .toList();
        applyJobRepository.deleteAll(demoApplications);

        List<SavedJob> demoCandidateSavedJobs = savedJobRepository.findAll().stream()
                .filter(savedJob -> demoCandidateIds.contains(savedJob.getCandidate().getUserId())).toList();
        savedJobRepository.deleteAll(demoCandidateSavedJobs);

        List<SuggestedMatch> demoMatches = suggestedMatchRepository.findAll().stream()
                .filter(match -> demoCvIds.contains(match.getCv().getCvId()) || demoJdIds.contains(match.getJd().getJdId()))
                .toList();
        suggestedMatchRepository.deleteAll(demoMatches);

        int deletedCvs = 0;
        for (Cv cv : demoCvs) {
            if (!applyJobRepository.existsByCv(cv)) {
                cvRepository.delete(cv);
                deletedCvs++;
            }
        }

        int deletedJds = 0;
        int preservedJobs = 0;
        for (Jd jd : demoJds) {
            if (applyJobRepository.existsByJd(jd) || savedJobRepository.existsByJd_JdId(jd.getJdId())) {
                jd.setStatus("CLOSED");
                jdRepository.save(jd);
                preservedJobs++;
            } else {
                jdRepository.delete(jd);
                deletedJds++;
            }
        }

        int deletedCandidates = 0;
        for (Candidate candidate : demoCandidates) {
            if (cvRepository.findByCandidate(candidate).isEmpty()
                    && savedJobRepository.findByCandidate_UserIdOrderBySavedAtDesc(candidate.getUserId()).isEmpty()) {
                candidateRepository.delete(candidate);
                deletedCandidates++;
            }
        }

        int deletedCompanies = 0;
        for (Recruitment recruiter : demoRecruiters) {
            if (jdRepository.findByRecruitment(recruiter).isEmpty()) {
                recruitmentRepository.delete(recruiter);
                deletedCompanies++;
            }
        }

        Map<String, Integer> result = new LinkedHashMap<>();
        result.put("applications", demoApplications.size());
        result.put("savedJobs", demoCandidateSavedJobs.size());
        result.put("matches", demoMatches.size());
        result.put("cvs", deletedCvs);
        result.put("jds", deletedJds);
        result.put("candidates", deletedCandidates);
        result.put("companies", deletedCompanies);
        result.put("demoJobsPreservedForRealReferences", preservedJobs);
        return result;
    }

    private boolean isDemoAccount(String email) {
        return email != null && (email.endsWith("@demo.local") || email.endsWith("@test.local"));
    }

    private boolean isDemoCompany(String email) {
        return email != null && email.endsWith("@demo.local");
    }

    private boolean hasDemoMarker(String metadata) {
        if (metadata == null || metadata.isBlank()) return false;
        try {
            JsonNode root = objectMapper.readTree(metadata);
            return root.path("demo").asBoolean(false);
        } catch (Exception ignored) {
            return false;
        }
    }
}
