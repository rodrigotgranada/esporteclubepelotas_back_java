package com.esporteclubepelotas.api.modules.setting.service;

import com.esporteclubepelotas.api.common.cache.FrontendRevalidationService;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ForbiddenException;
import com.esporteclubepelotas.api.common.security.RbacSecurityService;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.setting.dto.SettingResponseDto;
import com.esporteclubepelotas.api.modules.setting.dto.SettingUpdateDto;
import com.esporteclubepelotas.api.modules.setting.entity.Setting;
import com.esporteclubepelotas.api.modules.setting.repository.SettingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SettingServiceComingSoonTest {

    @Mock
    private SettingRepository settingRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private PortalWebSocketHandler webSocketHandler;
    @Mock
    private RbacSecurityService rbacSecurityService;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private FrontendRevalidationService frontendRevalidationService;

    @InjectMocks
    private SettingService settingService;
    private Setting existingSetting;

    @BeforeEach
    void setUp() {
        existingSetting = Setting.builder()
                .id(1L)
                .clubName("Esporte Clube Pelotas")
                .comingSoonEnabled(false)
                .build();

        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
        lenient().when(settingRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(existingSetting));
        lenient().when(settingRepository.save(any(Setting.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String roleName) {
        UserPrincipal principal = UserPrincipal.builder()
                .id("u-1")
                .email("user@ecpelotas.com.br")
                .role(roleName)
                .roles(List.of(roleName))
                .canAccessAdmin(true)
                .active(true)
                .build();
        var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
        lenient().when(rbacSecurityService.canWrite(any(), eq("settings"), eq("settings.manage"))).thenReturn(true);
    }

    @Test
    void nonOwnerCannotUpdateComingSoonMode() {
        authenticateAs("ADMIN");
        SettingUpdateDto dto = SettingUpdateDto.builder()
                .comingSoonEnabled(true)
                .comingSoonImageUrl("/uploads/settings/coming-soon/banner.png")
                .build();

        assertThrows(ForbiddenException.class, () -> settingService.updateSettings(dto, null));
        verify(settingRepository, never()).save(any());
    }

    @Test
    void ownerCannotEnableComingSoonWithoutImage() {
        authenticateAs("OWNER");
        SettingUpdateDto dto = SettingUpdateDto.builder()
                .comingSoonEnabled(true)
                .build();

        assertThrows(BusinessException.class, () -> settingService.updateSettings(dto, null));
    }

    @Test
    void ownerCanEnableComingSoonWithValidImageAndRevalidate() {
        authenticateAs("OWNER");
        SettingUpdateDto dto = SettingUpdateDto.builder()
                .comingSoonEnabled(true)
                .comingSoonImageUrl("/uploads/settings/coming-soon/em-breve.png")
                .build();

        SettingResponseDto result = settingService.updateSettings(dto, null);

        assertTrue(Boolean.TRUE.equals(result.getComingSoonEnabled()));
        assertEquals("/uploads/settings/coming-soon/em-breve.png", result.getComingSoonImageUrl());
        verify(webSocketHandler).broadcastAfterCommit("settings", "UPDATED", "global");
        verify(frontendRevalidationService).revalidateAfterCommit(eq(List.of("settings")), anyList());
    }
}
