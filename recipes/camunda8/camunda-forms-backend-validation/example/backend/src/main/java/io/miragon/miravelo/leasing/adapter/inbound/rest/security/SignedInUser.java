package io.miragon.miravelo.leasing.adapter.inbound.rest.security;

import io.miragon.miravelo.leasing.config.Role;
import io.miragon.miravelo.leasing.domain.CandidateGroup;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/** The signed-in user: their name, their roles as Spring Security grants them, and the candidate groups of the roles. */
public final class SignedInUser {

    private static final String AUTHORITY_PREFIX = "ROLE_";

    private SignedInUser() {}

    public static UserName name(final Authentication authentication) {
        return new UserName(authentication.getName());
    }

    public static List<Role> roles(final Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .flatMap(authority -> role(authority).stream())
                .sorted()
                .toList();
    }

    /** The candidate groups of the user's roles, the way user tasks name them. */
    public static Set<CandidateGroup> candidateGroups(final Authentication authentication) {
        return roles(authentication).stream().map(Role::candidateGroup).collect(Collectors.toUnmodifiableSet());
    }

    private static Optional<Role> role(final String authority) {
        if (authority == null || !authority.startsWith(AUTHORITY_PREFIX)) {
            return Optional.empty();
        }
        final String name = authority.substring(AUTHORITY_PREFIX.length());
        return Arrays.stream(Role.values()).filter(role -> role.name().equals(name)).findFirst();
    }
}
