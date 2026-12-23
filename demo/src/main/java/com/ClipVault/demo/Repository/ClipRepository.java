package com.ClipVault.demo.Repository;

import com.ClipVault.demo.Entity.Clip;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ClipRepository extends JpaRepository<Clip, Long> {
    List<Clip> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    List<Clip> findAllByOrderByCreatedAtDesc();
    Optional<Clip> findByIdAndUserId(Long id, Long userId);
    void deleteAllByUserId(Long userId);
}
