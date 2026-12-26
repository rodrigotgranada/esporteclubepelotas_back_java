package com.esporteclubepelotas.api.common.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FrontendRevalidationServiceTest {

    @Test
    void resolveTargetBaseUrl_prefersInternalRevalidateUrlWhenConfigured() {
        FrontendRevalidationService service = new FrontendRevalidationService(new ObjectMapper());
        ReflectionTestUtils.setField(service, "frontendUrl", "https://esporteclubepelotas.com.br/");
        ReflectionTestUtils.setField(service, "revalidateFrontendUrl", "http://frontend:3000/");

        assertEquals("http://frontend:3000", service.resolveTargetBaseUrl());
    }

    @Test
    void resolveTargetBaseUrl_fallsBackToPublicFrontendUrlWhenInternalUnset() {
        FrontendRevalidationService service = new FrontendRevalidationService(new ObjectMapper());
        ReflectionTestUtils.setField(service, "frontendUrl", "https://esporteclubepelotas.com.br/");
        ReflectionTestUtils.setField(service, "revalidateFrontendUrl", "");

        assertEquals("https://esporteclubepelotas.com.br", service.resolveTargetBaseUrl());
    }

    @Test
    void resolveTargetBaseUrl_returnsNullWhenBothBlank() {
        FrontendRevalidationService service = new FrontendRevalidationService(new ObjectMapper());
        ReflectionTestUtils.setField(service, "frontendUrl", " ");
        ReflectionTestUtils.setField(service, "revalidateFrontendUrl", null);

        assertNull(service.resolveTargetBaseUrl());
    }
}
