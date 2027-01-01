package com.esporteclubepelotas.api.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

@Component("rbac")
public class RbacSecurityService {

    public boolean canRead(Authentication authentication, String moduleSlug, String... extraGrants) {
        return checkAccess(authentication, moduleSlug, false, extraGrants);
    }

    public boolean canWrite(Authentication authentication, String moduleSlug, String... extraGrants) {
        return checkAccess(authentication, moduleSlug, true, extraGrants);
    }

    public boolean hasAnyRole(Authentication authentication, String... roleNames) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Set<String> authorities = extractAuthorities(authentication);
        for (String role : roleNames) {
            if (role == null || role.isBlank()) continue;
            String normalized = "ROLE_" + role.trim().toUpperCase();
            if (authorities.contains(normalized)) {
                return true;
            }
        }
        return false;
    }

    private boolean checkAccess(Authentication authentication, String moduleSlug, boolean writeRequired, String... extraGrants) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        Set<String> authorities = extractAuthorities(authentication);
        if (authorities.contains("ROLE_OWNER") || authorities.contains("ROLE_ADMIN") || authorities.contains("*")) {
            return true;
        }

        if (moduleSlug != null && !moduleSlug.isBlank()) {
            String slug = moduleSlug.trim().toLowerCase();
            if (authorities.contains(slug + ".manage")
                    || authorities.contains(slug + ".create")
                    || authorities.contains(slug + ".update")
                    || authorities.contains(slug + ".delete")
                    || (!writeRequired && authorities.contains(slug + ".read"))
                    || (!writeRequired && authorities.contains(slug + ".view"))) {
                return true;
            }
        }

        if (extraGrants != null) {
            for (String grant : extraGrants) {
                if (grant == null || grant.isBlank()) continue;
                String trimmed = grant.trim();
                if (trimmed.startsWith("module:")) {
                    String extraModule = trimmed.substring("module:".length()).trim().toLowerCase();
                    if (!extraModule.isBlank() && hasModulePermission(authorities, extraModule, writeRequired)) {
                        return true;
                    }
                    continue;
                }
                if (authorities.contains(trimmed) || authorities.contains("ROLE_" + trimmed.toUpperCase())) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean hasModulePermission(Set<String> authorities, String moduleSlug, boolean writeRequired) {
        return authorities.contains(moduleSlug + ".manage")
                || authorities.contains(moduleSlug + ".create")
                || authorities.contains(moduleSlug + ".update")
                || authorities.contains(moduleSlug + ".delete")
                || (!writeRequired && authorities.contains(moduleSlug + ".read"))
                || (!writeRequired && authorities.contains(moduleSlug + ".view"));
    }

    private Set<String> extractAuthorities(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
