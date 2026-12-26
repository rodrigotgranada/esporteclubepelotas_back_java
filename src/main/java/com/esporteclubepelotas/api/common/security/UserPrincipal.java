package com.esporteclubepelotas.api.common.security;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPrincipal implements UserDetails {

    private String id;
    private String name;
    private String email;
    private String cpf;
    private String password;
    private String role;
    @Builder.Default
    private List<String> roles = new ArrayList<>();
    private boolean canAccessAdmin;
    private List<String> permissions;
    private Integer tokenVersion;
    private boolean active;

    public List<String> getEffectiveRoles() {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        if (roles != null) {
            for (String r : roles) {
                if (r != null && !r.isBlank()) {
                    set.add(r.trim().toUpperCase());
                }
            }
        }
        if (role != null && !role.isBlank()) {
            set.add(role.trim().toUpperCase());
        }
        if (set.isEmpty()) {
            set.add("USER");
        }
        return new ArrayList<>(set);
    }

    public boolean hasRole(String targetRole) {
        if (targetRole == null || targetRole.isBlank()) return false;
        String normalized = targetRole.trim().toUpperCase();
        return getEffectiveRoles().stream().anyMatch(r -> r.equalsIgnoreCase(normalized));
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        java.util.LinkedHashSet<GrantedAuthority> authorities = new java.util.LinkedHashSet<>();
        for (String r : getEffectiveRoles()) {
            String roleName = r.startsWith("ROLE_") ? r : "ROLE_" + r;
            authorities.add(new SimpleGrantedAuthority(roleName));
        }
        if (permissions != null) {
            for (String perm : permissions) {
                if (perm != null && !perm.isBlank()) {
                    authorities.add(new SimpleGrantedAuthority(perm.trim()));
                }
            }
        }
        return new ArrayList<>(authorities);
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email != null ? email : cpf;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
