package com.esporteclubepelotas.api.modules.setting.dto;

import com.esporteclubepelotas.api.modules.setting.model.*;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SettingUpdateDto {

    private String clubLogoUrl;
    private List<String> clubLogoGallery;
    private String clubName;
    private List<SocialLinkItem> socialLinks;
    private List<ContactPhoneItem> contactPhones;
    private List<ContactEmailItem> contactEmails;
    private List<OpeningHourItem> openingHours;
    private List<FooterNavigationItem> footerNavigationLinks;
    private String stadiumName;
    private String stadiumAddress;
    private String googleMapsEmbedUrl;
    private String copyrightText;
    private String membershipSystemProvider;
    private String membershipExternalUrl;
    private List<YouthPillarItem> youthPillars;
    private YouthTryoutsConfig youthTryouts;

    // Loja Oficial (E-commerce Externo)
    @Size(max = 500, message = "O link da loja deve ter no máximo 500 caracteres.")
    private String storeExternalUrl;
    private Boolean storeIsOnlineActive;
    private Boolean newsletterIsActive;
    private Boolean publicAuthEnabled;
    private Boolean comingSoonEnabled;

    @Size(max = 1000, message = "A URL da imagem 'Em Breve' deve ter no máximo 1000 caracteres.")
    private String comingSoonImageUrl;
    private Boolean developerCreditEnabled;

    @Size(max = 120, message = "O nome de exibição do desenvolvedor deve ter no máximo 120 caracteres.")
    private String developerCreditName;

    @Size(max = 500, message = "O link do desenvolvedor deve ter no máximo 500 caracteres.")
    private String developerCreditUrl;
}
