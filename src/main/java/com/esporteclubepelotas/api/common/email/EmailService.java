package com.esporteclubepelotas.api.common.email;

public interface EmailService {

    record EmailAttachment(String filename, byte[] content, String contentType) {}

    void sendHtmlEmail(String to, String subject, String htmlContent);

    default void sendHtmlEmailSync(String to, String subject, String htmlContent) {
        sendHtmlEmail(to, subject, htmlContent);
    }

    default void sendHtmlEmailSync(String templateType, String to, String subject, String htmlContent) {
        sendHtmlEmailSync(to, subject, htmlContent);
    }

    default void sendHtmlEmailWithAttachmentSync(
            String templateType,
            String to,
            String subject,
            String htmlContent,
            EmailAttachment attachment
    ) {
        sendHtmlEmailSync(templateType, to, subject, htmlContent);
    }
}
