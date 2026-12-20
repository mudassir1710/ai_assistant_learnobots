package com.learnobots.backend.repository;

import com.learnobots.backend.entity.Learner;
import com.learnobots.backend.dto.LearnerOption;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;

public interface LearnerRepository extends JpaRepository<Learner, Long> {
    Optional<Learner> findByEmailIgnoreCase(String email);
    List<LearnerOption> findAllByOrderByNameAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Learner> findForShareById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Learner> findForUpdateById(Long id);
}