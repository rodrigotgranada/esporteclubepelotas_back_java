package com.esporteclubepelotas.api.modules.emailtemplate.repository;

import com.esporteclubepelotas.api.modules.emailtemplate.entity.EmailTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailTemplateRepository extends JpaRepository<EmailTemplate, UUID> {

    Optional<EmailTemplate> findByTemplateKey(String templateKey);

    List<EmailTemplate> findAllByOrderByTemplateKeyAsc();
}
