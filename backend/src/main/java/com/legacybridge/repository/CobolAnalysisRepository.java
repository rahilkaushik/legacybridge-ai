package com.legacybridge.repository;

import com.legacybridge.model.CobolAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.UUID;

@Repository
public interface CobolAnalysisRepository extends JpaRepository<CobolAnalysis, UUID> {
}
