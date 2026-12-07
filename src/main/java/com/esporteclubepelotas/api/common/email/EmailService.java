package com.esporteclubepelotas.api.common.email;

public interface EmailService {
    void sendHtmlEmail(String to, String subject, String htmlContent);

    default void sendHtmlEmailSync(String to, String subject, String htmlContent) {
        sendHtmlEmail(to, subject, htmlContent);
    }

    default void sendHtmlEmailSync(String templateType, String to, String subject, String htmlContent) {
        sendHtmlEmailSync(to, subject, htmlContent);
    }
}
