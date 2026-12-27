package app.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RestAuthenticationEntryPoint entryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.authenticationEntryPoint(entryPoint))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/ping", "/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/auth/register").permitAll()
                        .requestMatchers("/api/admin/**", "/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/computers", "/computers").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/computers/**", "/computers/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/computers/**", "/computers/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/computers/*/maintenance",
                                "/computers/*/maintenance",
                                "/api/computers/*/complete-maintenance",
                                "/computers/*/complete-maintenance"
                        ).hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .build();
    }
}
