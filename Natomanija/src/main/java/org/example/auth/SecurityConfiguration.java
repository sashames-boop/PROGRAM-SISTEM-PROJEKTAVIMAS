package org.example.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.savedrequest.NullRequestCache;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfiguration {

    @Bean
    public ApiSecurityErrorHandler apiSecurityErrorHandler(JsonMapper jsonMapper) {
        return new ApiSecurityErrorHandler(jsonMapper);
    }

    @Bean
    public SecurityFilterChain apiSecurity(HttpSecurity http, ApiSecurityErrorHandler errors) throws Exception {
        return http.securityMatcher("/api/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).requestCache(cache ->
                        cache.requestCache(new NullRequestCache())).authorizeHttpRequests(authorize ->
                        authorize.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        // Pereinamasis A/B prototipas: šios išimtys bus pašalintos perkėlus biblioteką.
                        .requestMatchers(HttpMethod.POST, "/api/demo/select-user", "/api/songs", "/api/transpose", "/api/transpose-by-key").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/songs", "/api/songs/*").permitAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/songs/*/title").permitAll()
                        .anyRequest().authenticated()).oauth2ResourceServer(oauth ->
                        oauth.jwt(Customizer.withDefaults()).authenticationEntryPoint(errors).accessDeniedHandler(errors))
                        .exceptionHandling(exceptions ->
                        exceptions.authenticationEntryPoint(errors).accessDeniedHandler(errors)).build();
    }
}
