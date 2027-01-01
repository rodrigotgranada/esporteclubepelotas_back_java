package com.esporteclubepelotas.api.modules.auth.service;

import com.esporteclubepelotas.api.common.email.EmailService;
import com.esporteclubepelotas.api.common.exception.BusinessException;
import com.esporteclubepelotas.api.common.exception.ForbiddenException;
import com.esporteclubepelotas.api.common.exception.UnauthorizedException;
import com.esporteclubepelotas.api.modules.setting.service.SettingService;
import com.esporteclubepelotas.api.common.security.AuthTokenStateService;
import com.esporteclubepelotas.api.common.security.JwtTokenProvider;
import com.esporteclubepelotas.api.common.security.UserPrincipal;
import com.esporteclubepelotas.api.common.storage.MediaUploadSanitizer;
import com.esporteclubepelotas.api.common.storage.StorageService;
import com.esporteclubepelotas.api.modules.auth.dto.*;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateDefaults;
import com.esporteclubepelotas.api.modules.emailtemplate.helper.EmailTemplateRenderer.RenderedEmail;
import com.esporteclubepelotas.api.modules.emailtemplate.service.EmailTemplateService;
import com.esporteclubepelotas.api.modules.membership.entity.EleventicketsMemberCache;
import com.esporteclubepelotas.api.modules.membership.repository.EleventicketsMemberCacheRepository;
import com.esporteclubepelotas.api.modules.role.entity.Role;
import com.esporteclubepelotas.api.modules.role.repository.RoleRepository;
import com.esporteclubepelotas.api.modules.user.dto.CreateUserDto;
import com.esporteclubepelotas.api.modules.user.entity.User;
import com.esporteclubepelotas.api.modules.user.entity.UserStatus;
import com.esporteclubepelotas.api.modules.user.helper.UserLockoutHelper;
import com.esporteclubepelotas.api.modules.user.repository.UserRepository;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final EleventicketsMemberCacheRepository cacheRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthTokenStateService authTokenStateService;
    private final StorageService storageService;
    private final EmailService emailService;
    private final EmailTemplateService emailTemplateService;
    private final SettingService settingService;

    @Value("${frontend.url:https://esporte-clube-pelotas-dev.vercel.app}")
    private String frontendUrl;

    @Transactional
    public AuthResponseDto login(LoginRequestDto request) {
        String rawIdentifier = request.getCpf() != null ? request.getCpf().trim() : "";
        String cleanCpf = rawIdentifier.replaceAll("[^0-9]", "");

        User user = null;
        if (!cleanCpf.isBlank()) {
            user = userRepository.findByCpf(cleanCpf).orElse(null);
        }
        if (user == null && !rawIdentifier.isBlank()) {
            user = userRepository.findByEmail(rawIdentifier.toLowerCase()).orElse(null);
        }

        if (user == null) {
            throw new UnauthorizedException("Credenciais inválidas");
        }

        UserLockoutHelper.checkLockout(user);

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            UserLockoutHelper.handleFailedLoginAttempt(user);
            userRepository.save(user);
            throw new UnauthorizedException("Credenciais inválidas");
        }

        if (!user.isActive() || user.getStatus() == UserStatus.BLOCKED || user.getStatus() == UserStatus.INACTIVE) {
            throw new UnauthorizedException("Conta inativa ou suspensa. Contate a administração.");
        }

        UserLockoutHelper.resetLoginAttempts(user);
        userRepository.save(user);

        UserPrincipal principal = toPrincipal(user);
        boolean publicAuthEnabled = isPublicAuthEnabled();
        if (!publicAuthEnabled && !request.isAdminPortal()) {
            throw new ForbiddenException("O acesso público de torcedores está desativado. Colaboradores da gestão devem acessar via /adm/login.");
        }
        if ((request.isAdminPortal() || !publicAuthEnabled) && !principal.isCanAccessAdmin()) {
            throw new ForbiddenException("Acesso restrito a usuários autorizados do painel de gestão.");
        }

        // Usuários com e-mail ainda não verificado seguem para /verify-email sem receber JWT privilegiado
        if (user.getStatus() == UserStatus.PENDING || !user.isEmailVerified()) {
            return AuthResponseDto.builder()
                    .accessToken("")
                    .refreshToken(null)
                    .user(UserSummaryDto.fromEntity(user))
                    .build();
        }

        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        String refreshToken = jwtTokenProvider.generateRefreshToken(principal);

        return AuthResponseDto.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .user(UserSummaryDto.fromEntity(user))
                .build();
    }

    @Transactional
    public UserSummaryDto register(CreateUserDto dto, MultipartFile avatar) {
        if (!isPublicAuthEnabled()) {
            throw new ForbiddenException("O cadastro público de torcedores está desativado no momento.");
        }

        String cleanEmail = dto.getEmail().trim().toLowerCase();
        String cleanCpf = dto.getCpf().replaceAll("[^0-9]", "");

        if (userRepository.existsByEmail(cleanEmail)) {
            throw new BusinessException("E-mail já está em uso.");
        }
        if (userRepository.existsByCpf(cleanCpf)) {
            throw new BusinessException("CPF já está em uso.");
        }

        // Auto-cadastro público é estritamente fixado na role padrão USER (ignora dto.getRole())
        Role role = roleRepository.findByName("USER").orElse(null);

        String code = String.format("%06d", new SecureRandom().nextInt(1_000_000));
        Instant expiresAt = Instant.now().plus(60, ChronoUnit.MINUTES);

        User user = User.builder()
                .firstName(dto.getFirstName().trim())
                .lastName(dto.getLastName().trim())
                .email(cleanEmail)
                .cpf(cleanCpf)
                .passwordHash(passwordEncoder.encode(dto.getPassword()))
                .birthDate(dto.getBirthDate())
                .phone(dto.getPhone())
                .role(role)
                .roles(role != null ? new LinkedHashSet<>(List.of(role)) : new LinkedHashSet<>())
                .status(UserStatus.PENDING)
                .isActive(true)
                .emailVerified(false)
                .verificationCode(code)
                .verificationCodeExpires(expiresAt)
                .phones(dto.getPhones())
                .addresses(dto.getAddresses())
                .preferences(dto.getPreferences())
                .build();

        // Auto-vínculo de sócio se o CPF constar no cache pré-importado da ElevenTickets
        Optional<EleventicketsMemberCache> cacheOpt = cacheRepository.findByCpf(cleanCpf);
        if (cacheOpt.isPresent()) {
            EleventicketsMemberCache cache = cacheOpt.get();
            if ("ACTIVE".equalsIgnoreCase(cache.getStatus())) {
                user.setSocio(true);
                user.setEleventicketsId(cache.getEleventicketsId());
                user.setSocioPlanName(cache.getPlanName());
                user.setSocioStatus("ACTIVE");
                user.setSocioSince(LocalDate.now());
                user.setSocioLastSyncedAt(Instant.now());
                Role socioRole = roleRepository.findByName("SOCIO").orElse(null);
                if (socioRole != null) {
                    user.assignRoles(List.of(socioRole));
                }
                log.info("🎉 Auto-vínculo de Sócio ElevenTickets realizado para novo cadastro: CPF {}", cleanCpf);
            }
        }

        User savedUser = userRepository.save(user);

        if (avatar != null && !avatar.isEmpty()) {
            String avatarUrl = MediaUploadSanitizer.uploadAndVerify(
                    avatar,
                    "users/" + savedUser.getId(),
                    "_profile.jpg",
                    MediaUploadSanitizer.MediaKind.IMAGE,
                    storageService,
                    "Falha ao enviar foto de perfil."
            );
            savedUser.setAvatarUrl(avatarUrl);
            savedUser = userRepository.save(savedUser);
        }

        RenderedEmail rendered = emailTemplateService.renderTemplate(
                EmailTemplateDefaults.KEY_EMAIL_VERIFICATION,
                java.util.Map.of("codigo", code, "validade_minutos", "60"),
                null
        );
        emailService.sendHtmlEmail(savedUser.getEmail(), rendered.subject(), rendered.html());

        return UserSummaryDto.fromEntity(savedUser);
    }

    @Transactional
    public AuthResponseDto verifyEmail(VerifyEmailRequestDto dto) {
        String cleanEmail = dto.getEmail().trim().toLowerCase();
        String cleanCode = dto.getCode().trim();

        User user = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() -> new BusinessException("Usuário não encontrado"));

        if (!isPublicAuthEnabled() && !hasManagementAccess(user)) {
            throw new ForbiddenException("O acesso público de torcedores está desativado no momento.");
        }

        if (user.getStatus() == UserStatus.ACTIVE && user.isEmailVerified()) {
            throw new BusinessException("Usuário já está com e-mail verificado");
        }

        UserLockoutHelper.checkLockout(user);

        if (user.getVerificationCode() == null || !user.getVerificationCode().equals(cleanCode)) {
            UserLockoutHelper.handleFailedLoginAttempt(user);
            userRepository.save(user);
            throw new BusinessException("Código de confirmação inválido");
        }

        if (user.getVerificationCodeExpires() != null && Instant.now().isAfter(user.getVerificationCodeExpires())) {
            throw new BusinessException("Código de confirmação expirado. Solicite um novo código.");
        }

        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setVerificationCode(null);
        user.setVerificationCodeExpires(null);
        UserLockoutHelper.resetLoginAttempts(user);
        userRepository.save(user);
        authTokenStateService.evictUserTokenState(user.getId());

        UserPrincipal principal = toPrincipal(user);
        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        String refreshToken = jwtTokenProvider.generateRefreshToken(principal);

        return AuthResponseDto.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .user(UserSummaryDto.fromEntity(user))
                .build();
    }

    @Transactional
    public void resendCode(String email) {
        if (email == null || email.isBlank()) {
            throw new BusinessException("O e-mail é obrigatório");
        }

        User user = userRepository.findByEmail(email.trim().toLowerCase()).orElse(null);
        if (user == null || (!isPublicAuthEnabled() && !hasManagementAccess(user))) {
            return;
        }

        if (user.getStatus() == UserStatus.ACTIVE && user.isEmailVerified()) {
            throw new BusinessException("Usuário já está verificado");
        }

        String code = String.format("%06d", new SecureRandom().nextInt(1_000_000));
        user.setVerificationCode(code);
        user.setVerificationCodeExpires(Instant.now().plus(60, ChronoUnit.MINUTES));
        userRepository.save(user);

        RenderedEmail rendered = emailTemplateService.renderTemplate(
                EmailTemplateDefaults.KEY_EMAIL_VERIFICATION_RESEND,
                java.util.Map.of("codigo", code, "validade_minutos", "60"),
                null
        );
        emailService.sendHtmlEmail(user.getEmail(), rendered.subject(), rendered.html());
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequestDto dto) {
        String identifier = dto.getEmail().trim();
        String cleanCpf = identifier.replaceAll("[^0-9]", "");

        User user = null;
        if (!cleanCpf.isBlank()) {
            user = userRepository.findByCpf(cleanCpf).orElse(null);
        }
        if (user == null) {
            user = userRepository.findByEmail(identifier.toLowerCase()).orElse(null);
        }

        if (user == null || (!isPublicAuthEnabled() && !hasManagementAccess(user))) {
            return;
        }

        String token = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        user.setResetPasswordToken(token);
        user.setResetPasswordExpires(Instant.now().plus(60, ChronoUnit.MINUTES));
        userRepository.save(user);

        String baseUrl = (frontendUrl != null && !frontendUrl.isBlank() ? frontendUrl : "http://localhost:7999").replaceAll("/+$", "");
        String resetUrl = baseUrl + "/reset-password?token=" + token;
        RenderedEmail rendered = emailTemplateService.renderTemplate(
                EmailTemplateDefaults.KEY_RESET_PASSWORD,
                java.util.Map.of("link_redefinicao", resetUrl, "validade_minutos", "60"),
                null
        );
        emailService.sendHtmlEmail(user.getEmail(), rendered.subject(), rendered.html());
    }

    @Transactional
    public void resetPassword(ResetPasswordRequestDto dto) {
        User user = userRepository.findByResetPasswordToken(dto.getToken().trim())
                .orElseThrow(() -> new BusinessException("Token de redefinição inválido ou expirado"));

        if (!isPublicAuthEnabled() && !hasManagementAccess(user)) {
            throw new ForbiddenException("O acesso público de torcedores está desativado no momento.");
        }

        if (user.getResetPasswordExpires() != null && Instant.now().isAfter(user.getResetPasswordExpires())) {
            throw new BusinessException("Token de redefinição expirado");
        }

        user.setPasswordHash(passwordEncoder.encode(dto.getNewPassword()));
        user.setResetPasswordToken(null);
        user.setResetPasswordExpires(null);
        user.setFailedLoginAttempts(0);
        user.setLockoutUntil(null);
        user.setTokenVersion(user.getTokenVersion() + 1);

        if (user.getStatus() == UserStatus.BLOCKED) {
            user.setStatus(UserStatus.ACTIVE);
        }

        userRepository.save(user);
        authTokenStateService.evictUserTokenState(user.getId());
    }

    @Transactional(readOnly = true)
    public AuthResponseDto refreshToken(RefreshTokenRequestDto request) {
        String token = request.getRefreshToken();
        if (!jwtTokenProvider.validateToken(token)) {
            throw new UnauthorizedException("Refresh token inválido ou expirado");
        }

        Claims claims = jwtTokenProvider.getClaimsFromToken(token);
        String type = claims.get("type", String.class);
        if (!"REFRESH".equalsIgnoreCase(type)) {
            throw new UnauthorizedException("Token fornecido não é um Refresh Token válido");
        }

        String userId = claims.getSubject();
        Integer tokenVersion = claims.get("tv", Integer.class);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("Usuário não encontrado"));

        if (!user.isActive() || !user.isEmailVerified() || user.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException("Conta inativa ou não verificada");
        }

        if (tokenVersion == null || tokenVersion != user.getTokenVersion()) {
            throw new UnauthorizedException("Sessão revogada. Faça login novamente.");
        }

        UserPrincipal principal = toPrincipal(user);
        if (!isPublicAuthEnabled() && !principal.isCanAccessAdmin()) {
            throw new ForbiddenException("O acesso público de torcedores foi desativado.");
        }

        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        String newRefreshToken = jwtTokenProvider.generateRefreshToken(principal);

        return AuthResponseDto.builder()
                .accessToken(accessToken)
                .refreshToken(newRefreshToken)
                .user(UserSummaryDto.fromEntity(user))
                .build();
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getMe(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("Usuário não encontrado"));
        return UserSummaryDto.fromEntity(user);
    }

    @Transactional
    public UserSummaryDto changePassword(String userId, ChangePasswordRequestDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("Usuário não encontrado"));

        if (!passwordEncoder.matches(dto.getCurrentPassword(), user.getPasswordHash())) {
            throw new BusinessException("Senha atual incorreta");
        }

        user.setPasswordHash(passwordEncoder.encode(dto.getNewPassword()));
        user.setMustChangePassword(false);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        authTokenStateService.evictUserTokenState(user.getId());

        return UserSummaryDto.fromEntity(user);
    }

    private boolean isPublicAuthEnabled() {
        var settings = settingService.getSettings();
        return settings == null || settings.getPublicAuthEnabled() == null || settings.getPublicAuthEnabled();
    }

    private boolean hasManagementAccess(User user) {
        if (user == null) return false;
        return user.getEffectiveRoles().stream().anyMatch(Role::isCanAccessAdmin)
                || user.getEffectivePermissionGroups().stream()
                        .anyMatch(com.esporteclubepelotas.api.modules.role.entity.PermissionGroup::isCanAccessAdmin);
    }

    private UserPrincipal toPrincipal(User user) {
        List<Role> effectiveRoles = user.getEffectiveRoles();
        List<com.esporteclubepelotas.api.modules.role.entity.PermissionGroup> effectiveGroups =
                user.getEffectivePermissionGroups();

        List<String> roleNames = effectiveRoles.stream()
                .map(r -> r.getName().trim().toUpperCase())
                .distinct()
                .toList();
        if (roleNames.isEmpty()) {
            roleNames = List.of("USER");
        }
        String primaryRoleName = user.getRole() != null ? user.getRole().getName() : roleNames.get(0);
        List<String> permissions = java.util.stream.Stream.concat(
                        effectiveRoles.stream()
                                .flatMap(r -> r.getPermissions() != null
                                        ? r.getPermissions().stream()
                                        : java.util.stream.Stream.empty()),
                        effectiveGroups.stream()
                                .flatMap(g -> g.getPermissions() != null
                                        ? g.getPermissions().stream()
                                        : java.util.stream.Stream.empty()))
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        boolean canAccessAdmin = effectiveRoles.stream().anyMatch(Role::isCanAccessAdmin)
                || effectiveGroups.stream()
                        .anyMatch(com.esporteclubepelotas.api.modules.role.entity.PermissionGroup::isCanAccessAdmin);

        return UserPrincipal.builder()
                .id(user.getId())
                .name(user.getFirstName() + " " + user.getLastName())
                .email(user.getEmail())
                .cpf(user.getCpf())
                .role(primaryRoleName)
                .roles(roleNames)
                .canAccessAdmin(canAccessAdmin)
                .permissions(permissions)
                .tokenVersion(user.getTokenVersion())
                .active(user.isActive())
                .build();
    }
}
