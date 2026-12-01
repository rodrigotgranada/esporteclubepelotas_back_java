package com.esporteclubepelotas.api.modules.ai.repository;

import com.esporteclubepelotas.api.modules.ai.entity.AiExecutionMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AiExecutionMetricRepository extends JpaRepository<AiExecutionMetric, UUID> {
    List<AiExecutionMetric> findByTraceIdOrderByCreatedAtDesc(String traceId);
}
