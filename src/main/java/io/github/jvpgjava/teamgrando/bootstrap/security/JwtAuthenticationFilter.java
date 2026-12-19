package io.github.jvpgjava.teamgrando.bootstrap.security;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.out.security.RsaJwtAccessTokenAdapter;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AuthenticatedActorQuery;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final RsaJwtAccessTokenAdapter jwtAdapter;
    private final AuthenticatedActorQuery authenticatedActorQuery;

    public JwtAuthenticationFilter(
            RsaJwtAccessTokenAdapter jwtAdapter, AuthenticatedActorQuery authenticatedActorQuery) {
        this.jwtAdapter = jwtAdapter;
        this.authenticatedActorQuery = authenticatedActorQuery;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String rawToken = header.substring(BEARER_PREFIX.length()).trim();
            jwtAdapter
                    .verify(rawToken)
                    .flatMap(verified ->
                            authenticatedActorQuery.findActiveActor(
                                    verified.accountId(), verified.sessionId()))
                    .ifPresent(actor -> {
                        AuthenticatedPrincipal principal =
                                new AuthenticatedPrincipal(
                                        actor.accountId(),
                                        actor.sessionId(),
                                        actor.roles().stream()
                                                .map(Role::name)
                                                .collect(Collectors.toUnmodifiableSet()),
                                        actor.mfaEnrollmentRequired());
                        List<SimpleGrantedAuthority> authorities =
                                actor.roles().stream()
                                        .map(role ->
                                                new SimpleGrantedAuthority("ROLE_" + role.name()))
                                        .toList();
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(
                                        principal, null, authorities);
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, private");
                    });
        }
        filterChain.doFilter(request, response);
    }
}
