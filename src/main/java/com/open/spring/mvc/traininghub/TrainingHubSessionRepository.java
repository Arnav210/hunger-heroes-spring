package com.open.spring.mvc.traininghub;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TrainingHubSessionRepository extends JpaRepository<TrainingHubSession, Long> {

    List<TrainingHubSession> findByPersonIdOrderByCreatedAtDesc(Long personId);

    Page<TrainingHubSession> findByLevelIdOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(
            String levelId,
            Pageable pageable);

    Page<TrainingHubSession> findAllByOrderByScoreDescTimePlayedSecondsAscCreatedAtDesc(Pageable pageable);
}