package com.recruitment.ai.repository;

import com.recruitment.ai.entity.ApplyJob;
import com.recruitment.ai.entity.Cv;
import com.recruitment.ai.entity.Jd;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Repository
public interface ApplyJobRepository extends JpaRepository<ApplyJob, UUID> {
    Optional<ApplyJob> findByCvAndJd(Cv cv, Jd jd);

    boolean existsByCandidateIdAndJd_JdId(UUID candidateId, UUID jdId);
    boolean existsByCv(Cv cv);
    boolean existsByJd(Jd jd);

    @Query("SELECT (COUNT(a) > 0) FROM ApplyJob a WHERE a.cv.cvId = :cvId AND a.jd.recruitment.userId = :recruiterId")
    boolean existsByCvIdAndRecruiterId(@Param("cvId") UUID cvId, @Param("recruiterId") UUID recruiterId);

    @Query("""
        SELECT a FROM ApplyJob a JOIN FETCH a.cv c JOIN FETCH c.candidate
        WHERE a.jd.recruitment.userId = :recruiterId
        ORDER BY CASE
          WHEN a.status = 'PENDING' THEN 0
          WHEN a.status = 'REVIEWING' THEN 1
          WHEN a.status = 'INTERVIEW' THEN 2
          WHEN a.status = 'PROBATION' THEN 3
          ELSE 4
        END ASC, a.applyTime DESC
        """)
    List<ApplyJob> findByRecruiterId(@Param("recruiterId") UUID recruiterId);

    @Query(value = """
        SELECT a FROM ApplyJob a JOIN FETCH a.cv c JOIN FETCH c.candidate JOIN FETCH a.jd j JOIN FETCH j.recruitment r
        WHERE r.userId = :recruiterId AND (CAST(:jdId AS uuid) IS NULL OR j.jdId = :jdId)
          AND (CAST(:status AS string) IS NULL OR a.status = :status)
          AND (CAST(:fit AS string) IS NULL OR (:fit = 'UNSCORED' AND a.matchScore IS NULL)
             OR (:fit = 'LOW' AND a.matchScore < 30)
             OR (:fit = 'MID' AND a.matchScore >= 30 AND a.matchScore < 70)
             OR (:fit = 'HIGH' AND a.matchScore >= 70))
          AND (CAST(:keyword AS string) IS NULL OR LOWER(c.candidate.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
             OR LOWER(c.cvTitle) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
             OR LOWER(j.jobTitle) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
        ORDER BY CASE
          WHEN a.status = 'PENDING' THEN 0
          WHEN a.status = 'REVIEWING' THEN 1
          WHEN a.status = 'INTERVIEW' THEN 2
          WHEN a.status = 'PROBATION' THEN 3
          ELSE 4
        END ASC, a.applyTime DESC
        """,
        countQuery = """
        SELECT COUNT(a) FROM ApplyJob a JOIN a.cv c JOIN a.jd j
        WHERE j.recruitment.userId = :recruiterId AND (CAST(:jdId AS uuid) IS NULL OR j.jdId = :jdId)
          AND (CAST(:status AS string) IS NULL OR a.status = :status)
          AND (CAST(:fit AS string) IS NULL OR (:fit = 'UNSCORED' AND a.matchScore IS NULL)
             OR (:fit = 'LOW' AND a.matchScore < 30)
             OR (:fit = 'MID' AND a.matchScore >= 30 AND a.matchScore < 70)
             OR (:fit = 'HIGH' AND a.matchScore >= 70))
          AND (CAST(:keyword AS string) IS NULL OR LOWER(c.candidate.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
             OR LOWER(c.cvTitle) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
             OR LOWER(j.jobTitle) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
        """)
    Page<ApplyJob> findRecruiterApplications(@Param("recruiterId") UUID recruiterId, @Param("jdId") UUID jdId,
            @Param("status") String status, @Param("fit") String fit, @Param("keyword") String keyword, Pageable pageable);

    @Query(value = """
        SELECT COUNT(*) total,
          COUNT(*) FILTER (WHERE a.match_score IS NULL) unscored,
          COUNT(*) FILTER (WHERE a.match_score < 30) low_fit,
          COUNT(*) FILTER (WHERE a.match_score >= 30 AND a.match_score < 70) review_fit,
          COUNT(*) FILTER (WHERE a.match_score >= 70) high_fit,
          COUNT(*) FILTER (WHERE a.status = 'INTERVIEW') interviewing,
          COUNT(*) FILTER (WHERE a.status = 'PROBATION') probation,
          COUNT(*) FILTER (WHERE a.status IN ('HIRED','ACCEPTED')) hired,
          COUNT(*) FILTER (WHERE a.status = 'REJECTED') rejected
        FROM apply_jobs a JOIN jds j ON j.jd_id = a.jd_id
        JOIN cvs c ON c.cv_id = a.cv_id JOIN candidates cand ON cand.user_id = c.candidate_id
        WHERE j.recruitment_id = :recruiterId AND (CAST(:jdId AS uuid) IS NULL OR a.jd_id = CAST(:jdId AS uuid))
          AND (CAST(:status AS text) IS NULL OR a.status = CAST(:status AS text))
          AND (CAST(:fit AS text) IS NULL OR (CAST(:fit AS text) = 'UNSCORED' AND a.match_score IS NULL)
             OR (CAST(:fit AS text) = 'LOW' AND a.match_score < 30)
             OR (CAST(:fit AS text) = 'MID' AND a.match_score >= 30 AND a.match_score < 70)
             OR (CAST(:fit AS text) = 'HIGH' AND a.match_score >= 70))
          AND (CAST(:keyword AS text) IS NULL
             OR LOWER(cand.full_name) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))
             OR LOWER(c.cv_title) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))
             OR LOWER(j.job_title) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')))
        """, nativeQuery = true)
    Object[] getRecruiterApplicationStats(@Param("recruiterId") UUID recruiterId, @Param("jdId") UUID jdId,
            @Param("status") String status, @Param("fit") String fit, @Param("keyword") String keyword);

    @Query("""
        SELECT a FROM ApplyJob a JOIN FETCH a.jd j JOIN FETCH j.recruitment
        WHERE a.cv.candidate.userId = :candidateId
        ORDER BY CASE
          WHEN a.status = 'PENDING' THEN 0
          WHEN a.status = 'REVIEWING' THEN 1
          WHEN a.status = 'INTERVIEW' THEN 2
          WHEN a.status = 'PROBATION' THEN 3
          ELSE 4
        END ASC, a.applyTime DESC
        """)
    List<ApplyJob> findByCandidateId(@Param("candidateId") UUID candidateId);

    @Query("""
        SELECT a FROM ApplyJob a JOIN FETCH a.jd j JOIN FETCH j.recruitment
        WHERE a.cv.candidate.userId = :candidateId AND a.cv.cvId = :cvId
        ORDER BY CASE
          WHEN a.status = 'PENDING' THEN 0
          WHEN a.status = 'REVIEWING' THEN 1
          WHEN a.status = 'INTERVIEW' THEN 2
          WHEN a.status = 'PROBATION' THEN 3
          ELSE 4
        END ASC, a.applyTime DESC
        """)
    List<ApplyJob> findByCandidateIdAndCvId(@Param("candidateId") UUID candidateId, @Param("cvId") UUID cvId);

    @Query("SELECT a FROM ApplyJob a JOIN FETCH a.jd j JOIN FETCH j.recruitment WHERE a.cv.candidate.userId = :candidateId AND a.jd.jdId = :jdId")
    Optional<ApplyJob> findByCandidateIdAndJdId(@Param("candidateId") UUID candidateId, @Param("jdId") UUID jdId);

    void deleteByCv(Cv cv);
    void deleteByJd(Jd jd);

    @Query(value = """
        SELECT j.job_title, r.company_name, a.status, a.match_score, a.apply_time
        FROM apply_jobs a
        JOIN jds j ON j.jd_id = a.jd_id
        JOIN recruitments r ON r.user_id = j.recruitment_id
        WHERE a.cv_id = :cvId
        ORDER BY CASE
          WHEN a.status = 'PENDING' THEN 0
          WHEN a.status = 'REVIEWING' THEN 1
          WHEN a.status = 'INTERVIEW' THEN 2
          WHEN a.status = 'PROBATION' THEN 3
          ELSE 4
        END ASC, a.apply_time DESC
        LIMIT 10
    """, nativeQuery = true)
    List<Object[]> findApplicationsByCvIdForChatbot(@Param("cvId") UUID cvId);

    @Query(value = """
        SELECT cand.full_name, c.cv_title, a.status, a.match_score, a.apply_time
        FROM apply_jobs a
        JOIN cvs c ON c.cv_id = a.cv_id
        JOIN candidates cand ON cand.user_id = c.candidate_id
        WHERE a.jd_id = :jdId
        ORDER BY CASE
          WHEN a.status = 'PENDING' THEN 0
          WHEN a.status = 'REVIEWING' THEN 1
          WHEN a.status = 'INTERVIEW' THEN 2
          WHEN a.status = 'PROBATION' THEN 3
          ELSE 4
        END ASC, a.apply_time DESC
        LIMIT 10
    """, nativeQuery = true)
    List<Object[]> findApplicationsByJdIdForChatbot(@Param("jdId") UUID jdId);
}
