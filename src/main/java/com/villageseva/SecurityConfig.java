package com.villageseva;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain chain(HttpSecurity http, JwtService jwt) throws Exception {
        return http
                .csrf(c -> c.disable())
                .cors(c -> {})
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/services/mine").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/services", "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/devices", "/api/devices/recover",
                                "/api/auth/login",
                                "/api/auth/register/send-otp", "/api/auth/register/verify-otp", "/api/auth/register/complete",
                                "/api/auth/forgot-password/send-otp", "/api/auth/forgot-password/verify-otp",
                                "/api/auth/forgot-password/reset",
                                "/api/auth/otp/send", "/api/auth/otp/verify").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new RateLimit(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new JwtFilter(jwt), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    UserDetailsService noPasswordUsers() { return new InMemoryUserDetailsManager(); }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.origins}") String origins) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::trim).toList());
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", c);
        return source;
    }

    static class JwtFilter extends OncePerRequestFilter {
        private final JwtService jwt;
        JwtFilter(JwtService jwt) { this.jwt = jwt; }

        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain next)
                throws ServletException, IOException {
            String h = req.getHeader("Authorization");
            if (h != null && h.startsWith("Bearer ")) {
                try {
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(jwt.deviceId(h.substring(7)), null, List.of()));
                } catch (Exception invalid) {
                    SecurityContextHolder.clearContext();
                }
            }
            next.doFilter(req, res);
        }
    }

    /** Per-IP throttling; OTP and password endpoints are intentionally tighter. */
    static class RateLimit extends OncePerRequestFilter {
        private final Map<String, Integer> hits = new ConcurrentHashMap<>();
        private volatile long minute;

        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain next)
                throws ServletException, IOException {
            long now = System.currentTimeMillis() / 60_000;
            if (now != minute) { hits.clear(); minute = now; }
            String path = req.getRequestURI();
            String kind = path.startsWith("/api/devices") ? "device"
                    : path.startsWith("/api/auth") ? "auth"
                    : req.getMethod().equals("GET") || req.getMethod().equals("OPTIONS") ? "read" : "write";
            int limit = kind.equals("device") ? 10 : kind.equals("auth") ? 10 : kind.equals("write") ? 30 : 200;
            if (hits.merge(req.getRemoteAddr() + kind, 1, Integer::sum) > limit) {
                res.setStatus(429);
                return;
            }
            next.doFilter(req, res);
        }
    }
}
