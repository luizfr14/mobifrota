package br.com.logistica.logistica.security;

import br.com.logistica.logistica.repository.MotoristaSessaoRepository;
import br.com.logistica.logistica.repository.UsuarioSessaoRepository;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class SecurityConfiguration {

    /** O filtro roda só dentro da cadeia do Spring Security (não registrar de novo no contêiner). */
    @Bean
    FilterRegistrationBean<TmsAuthenticationFilter> disableContainerFilterRegistration(TmsAuthenticationFilter filter) {
        FilterRegistrationBean<TmsAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(org.springframework.core.env.Environment env) {
        String configured = env.getProperty("tms.cors.allowed-origins", "http://localhost:5173,http://127.0.0.1:5173");
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(configured.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Location"));
        cors.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }

    @Bean
    PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }

    @Bean
    TmsAuthenticationFilter tmsAuthenticationFilter(MotoristaSessaoRepository motoristas, UsuarioSessaoRepository usuarios) {
        return new TmsAuthenticationFilter(motoristas, usuarios);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, TmsAuthenticationFilter filter) throws Exception {
        return http.cors(c -> { }).csrf(c -> c.disable()).formLogin(c -> c.disable()).httpBasic(c -> c.disable())
                .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(c -> c
                        .authenticationEntryPoint((req, res, e) -> { res.setStatus(401); res.setContentType("application/json;charset=UTF-8"); res.getWriter().write("{\"erro\":\"Sessão expirada ou inexistente. Entre novamente.\"}"); })
                        .accessDeniedHandler((req, res, e) -> { res.setStatus(403); res.setContentType("application/json;charset=UTF-8"); res.getWriter().write("{\"erro\":\"Seu perfil não tem permissão para esta ação.\"}"); }))
                .authorizeHttpRequests(c -> c
                        .requestMatchers("/api/motoristas/login", "/api/publico/**", "/api/auth/status", "/api/auth/setup", "/api/auth/login").permitAll()
                        .requestMatchers("/api/motorista/**").hasRole("MOTORISTA")
                        .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/centro-distribuicao").hasRole("ADMIN")
                        .requestMatchers("/api/**").hasRole("LOGISTICA")
                        .anyRequest().permitAll())
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
