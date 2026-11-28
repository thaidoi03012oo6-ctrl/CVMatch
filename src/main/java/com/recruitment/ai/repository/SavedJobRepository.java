package com.recruitment.ai.repository;

import com.recruitment.ai.entity.SavedJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavedJobRepository extends JpaRepository<SavedJob, UUID> {
    List<SavedJob> findByCandidate_UserIdOrderBySavedAtDesc(UUID candidateId);
    @Query("SELECT s FROM SavedJob s JOIN FETCH s.jd j JOIN FETCH j.recruitment WHERE s.candidate.userId = :candidateId ORDER BY s.savedAt DESC")
    List<SavedJob> findSavedWithJobDetails(@Param("candidateId") UUID candidateId);
    Optional<SavedJob> findByCandidate_UserIdAndJd_JdId(UUID candidateId, UUID jdId);
    boolean existsByJd_JdId(UUID jdId);
    void deleteByJd_JdId(UUID jdId);
}
