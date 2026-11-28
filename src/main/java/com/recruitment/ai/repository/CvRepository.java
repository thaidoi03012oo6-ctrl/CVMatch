package com.recruitment.ai.repository;

import com.recruitment.ai.entity.Candidate;
import com.recruitment.ai.entity.Cv;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CvRepository extends JpaRepository<Cv, UUID> {

    List<Cv> findByCandidate(Candidate candidate);
    List<Cv> findByDomain(String domain);

    @Query(value = """
        SELECT 
            c.cv_id,
            c.cv_title,
            cand.full_name,
            c.domain,
            c.raw_text,
            (1 - (c.vector <=> CAST(:jdVector AS vector))) AS similarity
        FROM cvs c
        JOIN candidates cand ON c.candidate_id = cand.user_id
        WHERE c.vector IS NOT NULL
          AND (c.status IS NULL OR c.status != 'HIDDEN')
          AND (:domainFilter IS NULL OR c.domain = :domainFilter)
        ORDER BY c.vector <=> CAST(:jdVector AS vector) ASC, c.created_at DESC, c.cv_id
        LIMIT :topK
    """, nativeQuery = true)
    List<Object[]> findTopKCvsByVectorSimilarity(
            @Param("jdVector") String jdVector,
            @Param("topK") int topK,
            @Param("domainFilter") String domainFilter
    );

    @Query(value = """
        SELECT c.cv_id, c.cv_title, cand.full_name, c.domain, c.raw_text,
               (1 - (c.vector <=> CAST(:jdVector AS vector))) AS similarity
        FROM cvs c JOIN candidates cand ON c.candidate_id = cand.user_id
        JOIN apply_jobs a ON a.cv_id = c.cv_id
        WHERE a.jd_id = :jdId
          AND (c.status IS NULL OR c.status != 'HIDDEN')
          AND (CAST(:domainFilter AS text) IS NULL OR c.domain = CAST(:domainFilter AS text))
        ORDER BY c.vector <=> CAST(:jdVector AS vector), c.created_at DESC, c.cv_id
        LIMIT :topK
        """, nativeQuery = true)
    List<Object[]> findAppliedCvsForJd(
            @Param("jdId") UUID jdId,
            @Param("jdVector") String jdVector,
            @Param("topK") int topK,
            @Param("domainFilter") String domainFilter);

    @Query(value = """
        SELECT DISTINCT c.cv_id, c.cv_title, cand.full_name, c.domain, c.raw_text,
               (1 - (c.vector <=> CAST(:queryVector AS vector))) AS similarity, c.created_at
        FROM cvs c JOIN candidates cand ON c.candidate_id = cand.user_id
        JOIN apply_jobs a ON a.cv_id = c.cv_id
        JOIN jds j ON j.jd_id = a.jd_id
        WHERE j.recruitment_id = :recruiterId
          AND (c.status IS NULL OR c.status != 'HIDDEN')
          AND (CAST(:domainFilter AS text) IS NULL OR c.domain = CAST(:domainFilter AS text))
        ORDER BY similarity DESC NULLS LAST, c.created_at DESC, c.cv_id
        LIMIT :topK
        """, nativeQuery = true)
    List<Object[]> findAppliedCvsForRecruiter(
            @Param("queryVector") String queryVector,
            @Param("recruiterId") UUID recruiterId,
            @Param("topK") int topK,
            @Param("domainFilter") String domainFilter);

    @Query(value = """
        SELECT 
            c.cv_id,
            c.cv_title,
            cand.full_name,
            c.domain,
            c.experience,
            c.khu_vuc,
            c.file_url,
            c.meta_data::text,
            (1 - (c.vector <=> CAST(:vector AS vector))) AS similarity
        FROM cvs c
        JOIN candidates cand ON c.candidate_id = cand.user_id
        WHERE 1 = 1
          AND (c.status IS NULL OR c.status != 'HIDDEN')
          AND (CAST(:recruiterId AS uuid) IS NULL OR EXISTS (
              SELECT 1 FROM apply_jobs a JOIN jds j ON j.jd_id = a.jd_id
              WHERE a.cv_id = c.cv_id AND j.recruitment_id = CAST(:recruiterId AS uuid)
          ))
          AND (CAST(:domain AS text) IS NULL OR CAST(:domain AS text) = '' OR LOWER(c.domain) LIKE LOWER(CONCAT('%', CAST(:domain AS text), '%')))
          AND (CAST(:khuVuc AS text) IS NULL OR CAST(:khuVuc AS text) = '' OR LOWER(c.khu_vuc) LIKE LOWER(CONCAT('%', CAST(:khuVuc AS text), '%')))
          AND (CAST(:keyword AS text) IS NULL OR CAST(:keyword AS text) = '' OR EXISTS (
               SELECT 1 FROM unnest(string_to_array(CAST(:keyword AS text), '|')) AS terms(term)
               WHERE LOWER(c.cv_title) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(c.raw_text) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(cand.full_name) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
          ))
        ORDER BY c.vector <=> CAST(:vector AS vector) ASC NULLS LAST, c.created_at DESC, c.cv_id
        LIMIT :topK
    """, nativeQuery = true)
    List<Object[]> searchCvs(
            @Param("vector") String vector,
            @Param("keyword") String keyword,
            @Param("domain") String domain,
            @Param("khuVuc") String khuVuc,
            @Param("topK") int topK,
            @Param("recruiterId") UUID recruiterId
    );

    @Query("SELECT c FROM Cv c JOIN FETCH c.candidate WHERE c.cvId = :cvId")
    java.util.Optional<Cv> findByIdWithCandidate(@Param("cvId") UUID cvId);

    @Query("SELECT COUNT(c) FROM Cv c WHERE c.status IS NULL OR c.status != 'HIDDEN'")
    long countActiveCvs();

    @Query(value = """
        SELECT
            c.cv_id,
            c.cv_title,
            cand.full_name,
            c.domain,
            c.experience,
            c.khu_vuc,
            LEFT(COALESCE(c.raw_text, ''), 300) AS short_text
        FROM cvs c
        JOIN candidates cand ON c.candidate_id = cand.user_id
        WHERE (c.status IS NULL OR c.status != 'HIDDEN')
          AND (CAST(:keywordsPipe AS text) IS NULL OR CAST(:keywordsPipe AS text) = '' OR EXISTS (
               SELECT 1 FROM unnest(string_to_array(CAST(:keywordsPipe AS text), '|')) AS terms(term)
               WHERE LOWER(c.cv_title) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(COALESCE(c.domain, '')) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(COALESCE(c.raw_text, '')) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
                  OR LOWER(cand.full_name) LIKE LOWER(CONCAT('%', TRIM(terms.term), '%'))
          ))
          AND (CAST(:domainPattern AS text) IS NULL OR CAST(:domainPattern AS text) = ''
               OR LOWER(COALESCE(c.domain, '')) LIKE LOWER(CONCAT('%', CAST(:domainPattern AS text), '%')))
        ORDER BY c.created_at DESC
        LIMIT :limitCount
    """, nativeQuery = true)
    List<Object[]> searchActiveCvsForChatbot(
            @Param("keywordsPipe") String keywordsPipe,
            @Param("domainPattern") String domainPattern,
            @Param("limitCount") int limitCount
    );
}
