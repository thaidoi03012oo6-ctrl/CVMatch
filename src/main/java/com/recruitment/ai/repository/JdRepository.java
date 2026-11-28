package com.recruitment.ai.repository;

import com.recruitment.ai.entity.Jd;
import com.recruitment.ai.entity.Recruitment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JdRepository extends JpaRepository<Jd, UUID> {

    List<Jd> findByRecruitment(Recruitment recruitment);
    List<Jd> findByStatus(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM Jd j WHERE j.jdId = :jdId")
    java.util.Optional<Jd> findByIdForUpdate(@Param("jdId") UUID jdId);

    @Query(value = """
        SELECT 
            j.jd_id,
            j.job_title,
            r.company_name,
            j.domain,
            j.raw_text,
            (1 - (j.vector <=> CAST(:cvVector AS vector))) AS similarity
        FROM jds j
        JOIN recruitments r ON j.recruitment_id = r.user_id
        WHERE j.status = 'OPEN'
          AND (j.deadline IS NULL OR j.deadline >= CURRENT_DATE)
          AND (:domainFilter IS NULL OR j.domain = :domainFilter)
        ORDER BY j.vector <=> CAST(:cvVector AS vector) ASC NULLS LAST, j.created_at DESC, j.jd_id
        LIMIT :topK
    """, nativeQuery = true)
    List<Object[]> findTopKJdsByVectorSimilarity(
            @Param("cvVector") String cvVector,
            @Param("topK") int topK,
            @Param("domainFilter") String domainFilter
    );

    @Query(value = """
        SELECT 
            j.jd_id,
            j.job_title,
            r.company_name,
            j.domain,
            j.experience,
            j.khu_vuc,
            j.min_salary,
            j.max_salary,
            j.description,
            (1 - (j.vector <=> CAST(:vector AS vector))) AS similarity,
            r.industry,
            j.experience,
            j.seniority,
            j.work_type,
            j.work_schedule,
            j.created_at
        FROM jds j
        JOIN recruitments r ON j.recruitment_id = r.user_id
        WHERE j.status = 'OPEN'
          AND (j.deadline IS NULL OR j.deadline >= CURRENT_DATE)
          AND (CAST(:domain AS text) IS NULL OR CAST(:domain AS text) = '' OR LOWER(j.domain) LIKE LOWER(CONCAT('%', CAST(:domain AS text), '%')))
          AND (CAST(:khuVuc AS text) IS NULL OR CAST(:khuVuc AS text) = '' OR LOWER(j.khu_vuc) LIKE LOWER(CONCAT('%', CAST(:khuVuc AS text), '%')))
          AND (CAST(:companyIndustry AS text) IS NULL OR CAST(:companyIndustry AS text) = '' OR LOWER(r.industry) LIKE LOWER(CONCAT('%', CAST(:companyIndustry AS text), '%')))
          AND (CAST(:experience AS text) IS NULL OR CAST(:experience AS text) = '' OR LOWER(j.experience) LIKE LOWER(CONCAT('%', CAST(:experience AS text), '%')))
          AND (CAST(:seniority AS text) IS NULL OR CAST(:seniority AS text) = '' OR LOWER(j.seniority) = LOWER(CAST(:seniority AS text)))
          AND (CAST(:workType AS text) IS NULL OR CAST(:workType AS text) = '' OR LOWER(j.work_type) = LOWER(CAST(:workType AS text)))
          AND (CAST(:workSchedule AS text) IS NULL OR CAST(:workSchedule AS text) = '' OR LOWER(j.work_schedule) LIKE LOWER(CONCAT('%', CAST(:workSchedule AS text), '%')))
          AND (CAST(:postedAfter AS date) IS NULL OR j.created_at::date >= CAST(:postedAfter AS date))
          AND (CAST(:minSalary AS numeric) IS NULL OR j.max_salary IS NULL OR j.max_salary >= CAST(:minSalary AS numeric))
          AND (CAST(:maxSalary AS numeric) IS NULL OR j.min_salary IS NULL OR j.min_salary <= CAST(:maxSalary AS numeric))
          AND (CAST(:keyword AS text) IS NULL OR CAST(:keyword AS text) = '' OR EXISTS (
               SELECT 1 FROM unnest(string_to_array(CAST(:keyword AS text), '|')) AS terms(term)
               WHERE LOWER(j.job_title) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(j.description) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(r.company_name) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
          ))
        ORDER BY j.vector <=> CAST(:vector AS vector) ASC NULLS LAST, j.created_at DESC, j.jd_id
        LIMIT :topK OFFSET :offset
    """, nativeQuery = true)
    List<Object[]> searchJds(
            @Param("vector") String vector,
            @Param("keyword") String keyword,
            @Param("domain") String domain,
            @Param("khuVuc") String khuVuc,
            @Param("companyIndustry") String companyIndustry,
            @Param("experience") String experience,
            @Param("seniority") String seniority,
            @Param("workType") String workType,
            @Param("workSchedule") String workSchedule,
            @Param("postedAfter") java.time.LocalDate postedAfter,
            @Param("minSalary") java.math.BigDecimal minSalary,
            @Param("maxSalary") java.math.BigDecimal maxSalary,
            @Param("topK") int topK,
            @Param("offset") int offset
    );

    @Query("SELECT j FROM Jd j JOIN FETCH j.recruitment WHERE j.jdId = :jdId")
    java.util.Optional<Jd> findByIdWithRecruitment(@Param("jdId") UUID jdId);

    @Query("SELECT COUNT(j) FROM Jd j WHERE j.status = 'OPEN' AND (j.deadline IS NULL OR j.deadline >= CURRENT_DATE)")
    long countActiveOpenJds();

    @Query(value = """
        SELECT
            j.jd_id,
            j.job_title,
            r.company_name,
            r.industry,
            j.domain,
            j.khu_vuc,
            j.min_salary,
            j.max_salary,
            j.experience,
            j.seniority,
            j.work_type,
            j.deadline,
            LEFT(COALESCE(j.description, ''), 350) AS short_desc
        FROM jds j
        JOIN recruitments r ON j.recruitment_id = r.user_id
        WHERE j.status = 'OPEN'
          AND (j.deadline IS NULL OR j.deadline >= CURRENT_DATE)
          AND (CAST(:keywordsPipe AS text) IS NULL OR CAST(:keywordsPipe AS text) = '' OR EXISTS (
               SELECT 1 FROM unnest(string_to_array(CAST(:keywordsPipe AS text), '|')) AS terms(term)
               WHERE LOWER(j.job_title) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(COALESCE(j.domain, '')) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(COALESCE(j.description, '')) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(COALESCE(j.raw_text, '')) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(r.company_name) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(COALESCE(r.industry, '')) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
          ))
          AND (CAST(:locationsPipe AS text) IS NULL OR CAST(:locationsPipe AS text) = '' OR EXISTS (
               SELECT 1 FROM unnest(string_to_array(CAST(:locationsPipe AS text), '|')) AS locs(loc)
               WHERE LOWER(COALESCE(j.khu_vuc, '')) LIKE LOWER(CONCAT('%', TRIM(locs.loc), '%'))
          ))
        ORDER BY j.created_at DESC
        LIMIT :limitCount
    """, nativeQuery = true)
    List<Object[]> searchOpenJobsForChatbot(
            @Param("keywordsPipe") String keywordsPipe,
            @Param("locationsPipe") String locationsPipe,
            @Param("limitCount") int limitCount
    );
}
