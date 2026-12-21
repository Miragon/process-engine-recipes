package io.miragon.miravelo.leasing.adapter.inbound.rest.security;

import io.miragon.miravelo.leasing.config.Role;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfFilter;

/**
 * Session login for the SPA: {@code POST /api/login} (form login, answers 204 or 401, never a redirect), the session
 * cookie identifies the user, the CSRF token travels as cookie {@code XSRF-TOKEN} and header {@code X-XSRF-TOKEN}.
 * Only sales people start applications; which task a user may see and complete is decided per task in
 * {@code TaskService}, so a task of other roles is 404, not 403.
 */
@Configuration
class SecurityConfiguration {

    static final String LOGIN = "/api/login";
    static final String LOGOUT = "/api/logout";

    // HttpSecurity.build() declares Exception.
    @Bean
    SecurityFilterChain api(final HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.spa())
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                .authorizeHttpRequests(requests -> requests
                        // The error dispatch of the servlet container: its status must reach the client unchanged.
                        .requestMatchers("/error")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**")
                        .authenticated()
                        .requestMatchers("/api/applications", "/api/applications/**")
                        .hasRole(Role.SALES.name())
                        .requestMatchers("/api/**")
                        .authenticated()
                        .anyRequest()
                        .denyAll())
                .formLogin(login -> login.loginProcessingUrl(LOGIN)
                        .successHandler((request, response, authentication) ->
                                response.setStatus(HttpStatus.NO_CONTENT.value()))
                        .failureHandler((request, response, exception) ->
                                response.setStatus(HttpStatus.UNAUTHORIZED.value())))
                .logout(logout -> logout.logoutUrl(LOGOUT)
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // 401 instead of a redirect to a login page: the SPA has its own.
                .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .requestCache(cache -> cache.disable())
                .httpBasic(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * Demo only: three people, password = user name. Sarah sells, Carl checks credit ratings, Nina has no role. A real
     * application asks its identity provider; nothing else in the backend depends on where the users come from.
     */
    @Bean
    UserDetailsService demoUsers() {
        return new InMemoryUserDetailsManager(
                User.withUsername("sarah").password("{noop}sarah").roles(Role.SALES.name()).build(),
                User.withUsername("carl").password("{noop}carl").roles(Role.CREDIT_OFFICER.name()).build(),
                User.withUsername("nina").password("{noop}nina").roles().build());
    }
}
