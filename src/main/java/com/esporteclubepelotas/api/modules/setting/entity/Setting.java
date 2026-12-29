package com.esporteclubepelotas.api.modules.setting.entity;

import com.esporteclubepelotas.api.modules.setting.model.*;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Setting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "club_logo_url", columnDefinition = "TEXT")
    private String clubLogoUrl;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "club_logo_gallery")
    private List<String> clubLogoGallery = new ArrayList<>();

    @Builder.Default
    @Column(name = "club_name", nullable = false)
    private String clubName = "Esporte Clube Pelotas";

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "social_links")
    private List<SocialLinkItem> socialLinks = new ArrayList<>();

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "contact_phones")
    private List<ContactPhoneItem> contactPhones = new ArrayList<>();

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "contact_emails")
    private List<ContactEmailItem> contactEmails = new ArrayList<>();

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "opening_hours")
    private List<OpeningHourItem> openingHours = new ArrayList<>();

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "footer_navigation_links")
    private List<FooterNavigationItem> footerNavigationLinks = new ArrayList<>();

    @Builder.Default
    @Column(name = "stadium_name")
    private String stadiumName = "Estádio Boca do Lobo";

    @Builder.Default
    @Column(name = "stadium_address", length = 500)
    private String stadiumAddress = "Av. Bento Gonçalves esquina Parque Dom Antônio Zattera - Pelotas/RS, CEP 96015-140";

    @Builder.Default
    @Column(name = "google_maps_embed_url", columnDefinition = "TEXT")
    private String googleMapsEmbedUrl = "https://maps.google.com/maps?q=Est%C3%A1dio+Boca+do+Lobo,+Pelotas+-+RS&t=&z=16&ie=UTF8&iwloc=&output=embed";

    @Builder.Default
    @Column(name = "copyright_text")
    private String copyrightText = "© 2026 Esporte Clube Pelotas. Todos os direitos reservados.";

    @Builder.Default
    @Column(name = "membership_system_provider", nullable = false, length = 50)
    private String membershipSystemProvider = "ELEVENTICKETS";

    @Builder.Default
    @Column(name = "membership_external_url", columnDefinition = "TEXT", nullable = false)
    private String membershipExternalUrl = "https://socioecpelotas.eleventickets.com/#/";

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "youth_pillars")
    private List<YouthPillarItem> youthPillars = new ArrayList<>();

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "youth_tryouts")
    private YouthTryoutsConfig youthTryouts = new YouthTryoutsConfig();

    // ==========================================
    // LOJA OFICIAL (E-COMMERCE EXTERNO)
    // ==========================================
    @Column(name = "store_external_url", length = 500)
    private String storeExternalUrl;

    @Builder.Default
    @Column(name = "store_is_online_active")
    private Boolean storeIsOnlineActive = false;

    @Builder.Default
    @Column(name = "newsletter_is_active", nullable = false)
    private Boolean newsletterIsActive = true;

    @Builder.Default
    @Column(name = "public_auth_enabled", nullable = false)
    private Boolean publicAuthEnabled = true;

    @Builder.Default
    @Column(name = "coming_soon_enabled", nullable = false)
    private Boolean comingSoonEnabled = false;

    @Column(name = "coming_soon_image_url", columnDefinition = "TEXT")
    private String comingSoonImageUrl;

    @Builder.Default
    @Column(name = "developer_credit_enabled", nullable = false)
    private Boolean developerCreditEnabled = false;

    @Column(name = "developer_credit_name", length = 120)
    private String developerCreditName;

    @Column(name = "developer_credit_url", length = 500)
    private String developerCreditUrl;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
