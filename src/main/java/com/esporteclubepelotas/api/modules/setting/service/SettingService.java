package com.esporteclubepelotas.api.modules.setting.service;

import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ForbiddenException;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.common.websocket.PortalWebSocketHandler;
import com.esporteclubepelotas.api.modules.membership.dto.MembershipSystemConfigDto;
import com.esporteclubepelotas.api.modules.setting.dto.SettingResponseDto;
import com.esporteclubepelotas.api.modules.setting.dto.SettingUpdateDto;
import com.esporteclubepelotas.api.modules.setting.entity.Setting;
import com.esporteclubepelotas.api.modules.setting.model.*;
import com.esporteclubepelotas.api.modules.setting.repository.SettingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SettingService {

    private final SettingRepository settingRepository;
    private final StorageService storageService;
    private final TransactionTemplate transactionTemplate;
    private final PortalWebSocketHandler webSocketHandler;

    @Cacheable(value = "publicSettings", sync = true)
    @Transactional
    public SettingResponseDto getSettings() {
        Setting setting = settingRepository.findFirstByOrderByIdAsc()
                .orElseGet(this::createDefaultSettings);
        return SettingResponseDto.fromEntity(setting);
    }

    public Map<String, String> uploadStandaloneLogo(MultipartFile file) {
        String logoUrl = MediaUploadSanitizer.uploadAndVerify(
                file,
                "settings",
                "club-logo-" + System.currentTimeMillis() + ".png",
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar logotipo do clube."
        );
        return Map.of("url", logoUrl);
    }

    public Map<String, String> uploadStoreFacade(MultipartFile file) {
        String facadeUrl = MediaUploadSanitizer.uploadAndVerify(
                file,
                "settings",
                "store-facade-" + System.currentTimeMillis() + ".jpg",
                MediaUploadSanitizer.MediaKind.IMAGE,
                storageService,
                "Falha ao enviar foto da fachada da loja."
        );
        return Map.of("url", facadeUrl);
    }

    @CacheEvict(value = "publicSettings", allEntries = true)
    public SettingResponseDto updateSettings(SettingUpdateDto dto, MultipartFile logoFile) {
        // Upload prévio fora de transação JDBC para não prender conexão do pool durante I/O Firebase
        String uploadedLogoUrl = (logoFile != null && !logoFile.isEmpty())
                ? MediaUploadSanitizer.uploadAndVerify(
                        logoFile,
                        "settings",
                        "club-logo-" + System.currentTimeMillis() + ".png",
                        MediaUploadSanitizer.MediaKind.IMAGE,
                        storageService,
                        "Falha ao processar arquivo de logo."
                )
                : null;

        return transactionTemplate.execute(status -> {
            Setting setting = settingRepository.findFirstByOrderByIdAsc()
                    .orElseGet(this::createDefaultSettings);

            if (dto != null) {
                if (dto.getClubName() != null) setting.setClubName(dto.getClubName());
                if (dto.getClubLogoUrl() != null && !MediaUploadSanitizer.isBlobUrl(dto.getClubLogoUrl())) {
                    setting.setClubLogoUrl(MediaUploadSanitizer.sanitizeNullableUrl(dto.getClubLogoUrl()));
                }
                if (dto.getClubLogoGallery() != null) {
                    setting.setClubLogoGallery(MediaUploadSanitizer.sanitizeUrlList(dto.getClubLogoGallery()));
                }
                if (dto.getSocialLinks() != null) setting.setSocialLinks(new ArrayList<>(dto.getSocialLinks()));
                if (dto.getContactPhones() != null) setting.setContactPhones(new ArrayList<>(dto.getContactPhones()));
                if (dto.getContactEmails() != null) setting.setContactEmails(new ArrayList<>(dto.getContactEmails()));
                if (dto.getOpeningHours() != null) setting.setOpeningHours(new ArrayList<>(dto.getOpeningHours()));
                if (dto.getFooterNavigationLinks() != null) setting.setFooterNavigationLinks(new ArrayList<>(dto.getFooterNavigationLinks()));
                if (dto.getStadiumName() != null) setting.setStadiumName(dto.getStadiumName());
                if (dto.getStadiumAddress() != null) setting.setStadiumAddress(dto.getStadiumAddress());
                if (dto.getGoogleMapsEmbedUrl() != null) setting.setGoogleMapsEmbedUrl(dto.getGoogleMapsEmbedUrl());
                if (dto.getCopyrightText() != null) setting.setCopyrightText(dto.getCopyrightText());
                if (dto.getMembershipSystemProvider() != null) setting.setMembershipSystemProvider(dto.getMembershipSystemProvider().trim().toUpperCase());
                if (dto.getMembershipExternalUrl() != null) setting.setMembershipExternalUrl(dto.getMembershipExternalUrl().trim());
                if (dto.getYouthPillars() != null) setting.setYouthPillars(new ArrayList<>(dto.getYouthPillars()));
                if (dto.getYouthTryouts() != null) setting.setYouthTryouts(dto.getYouthTryouts());

                // Loja Oficial Alcateia
                if (dto.getStoreName() != null) setting.setStoreName(dto.getStoreName().trim());
                if (dto.getStoreDescription() != null) setting.setStoreDescription(dto.getStoreDescription().trim());
                if (dto.getStoreFacadeUrl() != null && !MediaUploadSanitizer.isBlobUrl(dto.getStoreFacadeUrl())) {
                    setting.setStoreFacadeUrl(MediaUploadSanitizer.sanitizeNullableUrl(dto.getStoreFacadeUrl()));
                }
                if (dto.getStoreExternalUrl() != null) setting.setStoreExternalUrl(dto.getStoreExternalUrl().trim());
                if (dto.getStoreIsOnlineActive() != null) setting.setStoreIsOnlineActive(dto.getStoreIsOnlineActive());
                if (dto.getStoreInstagramUrl() != null) setting.setStoreInstagramUrl(dto.getStoreInstagramUrl().trim());
                if (dto.getStoreInstagramDescription() != null) setting.setStoreInstagramDescription(dto.getStoreInstagramDescription().trim());
                if (dto.getStoreWhatsappNumber() != null) setting.setStoreWhatsappNumber(dto.getStoreWhatsappNumber().trim());
                if (dto.getStoreWhatsappDescription() != null) setting.setStoreWhatsappDescription(dto.getStoreWhatsappDescription().trim());
                if (dto.getStoreWhatsappMessage() != null) setting.setStoreWhatsappMessage(dto.getStoreWhatsappMessage().trim());
                if (dto.getStoreOpeningHours() != null) setting.setStoreOpeningHours(dto.getStoreOpeningHours().trim());
                if (dto.getStoreAddress() != null) setting.setStoreAddress(dto.getStoreAddress().trim());
                if (dto.getStoreHasMemberDiscount() != null) setting.setStoreHasMemberDiscount(dto.getStoreHasMemberDiscount());
                if (dto.getStoreMemberDiscountText() != null) setting.setStoreMemberDiscountText(dto.getStoreMemberDiscountText().trim());
                if (dto.getNewsletterIsActive() != null) setting.setNewsletterIsActive(dto.getNewsletterIsActive());
                if (dto.getAiAssistantEnabled() != null) {
                    if (!isCurrentUserOwner()) {
                        throw new ForbiddenException("Apenas o usuário OWNER pode ativar ou desativar o Assistente de IA.");
                    }
                    setting.setAiAssistantEnabled(dto.getAiAssistantEnabled());
                }

                applyDeveloperCreditUpdates(setting, dto);
            }

            if (uploadedLogoUrl != null) {
                setting.setClubLogoUrl(uploadedLogoUrl);

                List<String> currentGallery = setting.getClubLogoGallery() != null
                        ? new ArrayList<>(setting.getClubLogoGallery())
                        : new ArrayList<>();
                if (!currentGallery.contains(uploadedLogoUrl)) {
                    currentGallery.add(0, uploadedLogoUrl);
                }
                setting.setClubLogoGallery(currentGallery);
            }

            Setting saved = settingRepository.save(setting);
            webSocketHandler.broadcastAfterCommit("settings", "UPDATED", "global");
            return SettingResponseDto.fromEntity(saved);
        });
    }

    public MembershipSystemConfigDto getMembershipSystemConfig() {
        SettingResponseDto settings = getSettings();
        return MembershipSystemConfigDto.builder()
                .provider(settings.getMembershipSystemProvider() != null ? settings.getMembershipSystemProvider() : "ELEVENTICKETS")
                .externalUrl(settings.getMembershipExternalUrl() != null ? settings.getMembershipExternalUrl() : "https://socioecpelotas.eleventickets.com/#/")
                .build();
    }

    @CacheEvict(value = "publicSettings", allEntries = true)
    public MembershipSystemConfigDto updateMembershipSystemConfig(MembershipSystemConfigDto dto) {
        String provider = (dto.getProvider() != null && !dto.getProvider().isBlank())
                ? dto.getProvider().trim().toUpperCase()
                : "ELEVENTICKETS";
        String externalUrl = (dto.getExternalUrl() != null && !dto.getExternalUrl().isBlank())
                ? dto.getExternalUrl().trim()
                : "https://socioecpelotas.eleventickets.com/#/";

        SettingUpdateDto updateDto = SettingUpdateDto.builder()
                .membershipSystemProvider(provider)
                .membershipExternalUrl(externalUrl)
                .build();

        updateSettings(updateDto, null);
        webSocketHandler.broadcastAfterCommit("membership_config", "UPDATED", provider);
        return MembershipSystemConfigDto.builder()
                .provider(provider)
                .externalUrl(externalUrl)
                .build();
    }

    @Transactional(readOnly = true)
    public boolean isAiAssistantEnabled() {
        return settingRepository.findFirstByOrderByIdAsc()
                .map(s -> !Boolean.FALSE.equals(s.getAiAssistantEnabled()))
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<String> getConfiguredAiProvider() {
        return settingRepository.findFirstByOrderByIdAsc()
                .map(Setting::getAiProvider)
                .filter(p -> p != null && !p.isBlank());
    }

    @CacheEvict(value = "publicSettings", allEntries = true)
    @Transactional
    public String setAiProvider(String rawProvider) {
        String normalized = rawProvider != null ? rawProvider.trim().toUpperCase(Locale.ROOT) : "";
        if (!"MOCK".equals(normalized) && !"GEMINI".equals(normalized) && !"GROQ".equals(normalized)) {
            throw new BusinessException(
                    "Provedor de IA inválido. Utilize MOCK, GEMINI ou GROQ.",
                    HttpStatus.BAD_REQUEST
            );
        }
        Setting setting = settingRepository.findFirstByOrderByIdAsc()
                .orElseGet(this::createDefaultSettings);
        setting.setAiProvider(normalized);
        settingRepository.save(setting);
        webSocketHandler.broadcastAfterCommit("settings", "AI_PROVIDER_UPDATED", normalized);
        return normalized;
    }

    @CacheEvict(value = "publicSettings", allEntries = true)
    @Transactional
    public boolean setAiAssistantEnabled(boolean enabled) {
        Setting setting = settingRepository.findFirstByOrderByIdAsc()
                .orElseGet(this::createDefaultSettings);
        setting.setAiAssistantEnabled(enabled);
        settingRepository.save(setting);
        webSocketHandler.broadcastAfterCommit(
                "settings",
                enabled ? "AI_ASSISTANT_ENABLED" : "AI_ASSISTANT_DISABLED",
                "global"
        );
        return enabled;
    }

    @Transactional
    public void seedDefaultSettings() {
        if (settingRepository.count() == 0) {
            log.info("🌱 [SettingService] Cadastrando Configurações Globais Padrão do Portal...");
            createDefaultSettings();
            log.info("✅ [SettingService] Configurações Padrão cadastradas com sucesso!");
        }
    }

    private Setting createDefaultSettings() {
        List<SocialLinkItem> socialLinks = List.of(
                SocialLinkItem.builder().platform("instagram").label("Instagram").url("https://instagram.com/ecpelotas").build(),
                SocialLinkItem.builder().platform("facebook").label("Facebook").url("https://facebook.com/ecpelotas").build(),
                SocialLinkItem.builder().platform("x").label("X (Twitter)").url("https://x.com/ecpelotas").build(),
                SocialLinkItem.builder().platform("youtube").label("YouTube").url("https://youtube.com/@ecpelotastv").build()
        );

        List<ContactPhoneItem> phones = List.of(
                ContactPhoneItem.builder().label("Secretaria Geral").number("(53) 3222-3022").isWhatsapp(false).build(),
                ContactPhoneItem.builder().label("Central de Sócios (WhatsApp)").number("(53) 99999-1908").isWhatsapp(true).build()
        );

        List<ContactEmailItem> emails = List.of(
                ContactEmailItem.builder().label("Contato Geral").email("contato@esporteclubepelotas.com.br").build(),
                ContactEmailItem.builder().label("Secretaria / Sócios").email("socios@esporteclubepelotas.com.br").build()
        );

        List<OpeningHourItem> openingHours = List.of(
                OpeningHourItem.builder().department("Secretaria & Loja Oficial").schedule("Segunda a Sexta: 09:00 às 18:00 | Sábado: 09:00 às 12:30").build()
        );

        List<FooterNavigationItem> footerLinks = List.of(
                FooterNavigationItem.builder().label("O Clube").url("/historia").isVisible(true).isExternal(false).build(),
                FooterNavigationItem.builder().label("Elenco Atual").url("/futebol").isVisible(true).isExternal(false).build(),
                FooterNavigationItem.builder().label("Quadro Social").url("/socio").isVisible(true).isExternal(false).build(),
                FooterNavigationItem.builder().label("Galeria de Ídolos").url("/idolos").isVisible(true).isExternal(false).build(),
                FooterNavigationItem.builder().label("Notícias").url("/noticias").isVisible(true).isExternal(false).build()
        );

        Setting setting = Setting.builder()
                .clubName("Esporte Clube Pelotas")
                .clubLogoUrl("/images/pelotas-logo.png")
                .clubLogoGallery(new ArrayList<>())
                .socialLinks(socialLinks)
                .contactPhones(phones)
                .contactEmails(emails)
                .openingHours(openingHours)
                .footerNavigationLinks(footerLinks)
                .stadiumName("Estádio Boca do Lobo")
                .stadiumAddress("Av. Bento Gonçalves esquina Parque Dom Antônio Zattera - Pelotas/RS, CEP 96015-140")
                .googleMapsEmbedUrl("https://maps.google.com/maps?q=Est%C3%A1dio+Boca+do+Lobo,+Pelotas+-+RS&t=&z=16&ie=UTF8&iwloc=&output=embed")
                .copyrightText("© 2026 Esporte Clube Pelotas. Todos os direitos reservados.")
                .storeName("Alcateia")
                .storeDescription("Vista o manto áureo-cerúleo e apoie o Esporte Clube Pelotas. Produtos oficiais, camisas de jogo, linha casual e acessórios exclusivos.")
                .storeFacadeUrl(null)
                .storeExternalUrl(null)
                .storeIsOnlineActive(false)
                .storeInstagramUrl("https://www.instagram.com/alcateia.ecpelotas/")
                .storeInstagramDescription("Acompanhe lançamentos de uniformes, bastidores da boutique, reposições e novidades diárias em primeira mão.")
                .storeWhatsappNumber("5553999999999")
                .storeWhatsappDescription("Consulte tamanhos disponíveis, envie seu comprovante e garanta seu manto com atendimento personalizado.")
                .storeWhatsappMessage("Olá! Gostaria de informações sobre produtos e mantos oficiais do E.C. Pelotas.")
                .storeOpeningHours("Segunda a Sexta: 09h às 19h | Sábado: 09h às 13h | Dias de jogos na Boca do Lobo: até o intervalo")
                .storeAddress("Estádio Boca do Lobo - Av. Bento Gonçalves esquina Parque Dom Antônio Zattera - Pelotas/RS")
                .storeHasMemberDiscount(true)
                .storeMemberDiscountText("Sócios do Pelotas em dia têm desconto exclusivo em produtos e mantos oficiais mediante apresentação da carteirinha física ou digital.")
                .build();

        return settingRepository.save(setting);
    }

    private void applyDeveloperCreditUpdates(Setting setting, SettingUpdateDto dto) {
        boolean hasCreditUpdate = dto.getDeveloperCreditEnabled() != null
                || dto.getDeveloperCreditName() != null
                || dto.getDeveloperCreditUrl() != null;
        if (!hasCreditUpdate) {
            return;
        }

        if (!isCurrentUserOwner()) {
            throw new ForbiddenException("Apenas o usuário OWNER pode alterar as configurações de créditos no rodapé.");
        }

        if (dto.getDeveloperCreditName() != null) {
            String trimmedName = dto.getDeveloperCreditName().trim();
            setting.setDeveloperCreditName(trimmedName.isEmpty() ? null : trimmedName);
        }

        if (dto.getDeveloperCreditUrl() != null) {
            setting.setDeveloperCreditUrl(normalizeDeveloperCreditUrl(dto.getDeveloperCreditUrl()));
        }

        if (dto.getDeveloperCreditEnabled() != null) {
            setting.setDeveloperCreditEnabled(dto.getDeveloperCreditEnabled());
        }

        if (Boolean.TRUE.equals(setting.getDeveloperCreditEnabled())
                && (setting.getDeveloperCreditName() == null || setting.getDeveloperCreditName().isBlank())) {
            throw new BusinessException(
                    "Informe o nome de exibição do desenvolvedor antes de ativar os créditos no rodapé.",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private boolean isCurrentUserOwner() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        if (auth.getPrincipal() instanceof UserPrincipal principal) {
            return "OWNER".equalsIgnoreCase(principal.getRole())
                    || "ROLE_OWNER".equalsIgnoreCase(principal.getRole());
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_OWNER".equalsIgnoreCase(a.getAuthority())
                        || "OWNER".equalsIgnoreCase(a.getAuthority()));
    }

    private String normalizeDeveloperCreditUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        try {
            URI parsed = URI.create(trimmed);
            String scheme = parsed.getScheme() != null ? parsed.getScheme().toLowerCase(Locale.ROOT) : "";
            if ((!"http".equals(scheme) && !"https".equals(scheme))
                    || parsed.getHost() == null || parsed.getHost().isBlank()) {
                throw new BusinessException(
                        "O link do desenvolvedor deve ser uma URL válida iniciando com http:// ou https://.",
                        HttpStatus.BAD_REQUEST
                );
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "O link do desenvolvedor deve ser uma URL válida iniciando com http:// ou https://.",
                    HttpStatus.BAD_REQUEST
            );
        }
    }
}
