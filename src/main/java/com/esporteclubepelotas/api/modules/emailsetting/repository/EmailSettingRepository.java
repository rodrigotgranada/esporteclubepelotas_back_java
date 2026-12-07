package com.esporteclubepelotas.api.modules.emailsetting.repository;

import com.esporteclubepelotas.api.modules.emailsetting.entity.EmailSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailSettingRepository extends JpaRepository<EmailSetting, String> {
}
