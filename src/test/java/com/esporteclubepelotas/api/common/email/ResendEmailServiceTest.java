package com.esporteclubepelotas.api.common.email;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResendEmailServiceTest {

    @Test
    void formatResendErrorMessage_translatesOnboardingRestrictionWithOwnerEmail() {
        RuntimeException ex = new RuntimeException(
                "403 Forbidden: {\"message\":\"You can only send testing emails to your own email address (esporteclubepelotasadmin@gmail.com). To send emails to other recipients, please verify a domain at resend.com/domains.\",\"name\":\"validation_error\",\"statusCode\":403}"
        );

        String message = ResendEmailService.formatResendErrorMessage(ex);

        assertTrue(message.contains("modo de testes"));
        assertTrue(message.contains("esporteclubepelotasadmin@gmail.com"));
        assertFalse(message.contains("{"));
    }

    @Test
    void formatResendErrorMessage_translatesInvalidApiKey() {
        RuntimeException ex = new RuntimeException(
                "401 Unauthorized: {\"message\":\"API key is invalid\",\"statusCode\":401}"
        );

        String message = ResendEmailService.formatResendErrorMessage(ex);

        assertTrue(message.contains("Chave de API do Resend inválida"));
    }

    @Test
    void formatSmtpErrorMessage_translatesAuthFailure() {
        RuntimeException ex = new RuntimeException("Authentication failed; 535 5.7.8 Error");

        String message = ResendEmailService.formatSmtpErrorMessage("smtp.office365.com", ex);

        assertTrue(message.contains("Falha de autenticação"));
        assertTrue(message.contains("smtp.office365.com"));
    }
}
