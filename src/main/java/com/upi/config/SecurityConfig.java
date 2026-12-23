package com.upi.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;

@Configuration
public class SecurityConfig {

    /**
     * Uploading a packet needs no login on purpose. Any stranger's phone may be the bridge, so the server trusts
     * the sender's signature inside the packet and not the phone that delivers it.
     */
    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/packets").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/server-key").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/demo.css", "/demo.js", "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs/**", "/actuator/health").permitAll()
                        .anyRequest().authenticated())
                // Set explicitly, because the default sends an empty 401 to requests made by JavaScript.
                .httpBasic(basic -> basic.authenticationEntryPoint(loginRequired()))
                // Stateless API without cookies, so there is no session that CSRF could abuse.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .build();
    }

    /** Uses sendError, so {@link com.upi.exception.ProblemErrorController} writes the body. */
    private static BasicAuthenticationEntryPoint loginRequired() {
        BasicAuthenticationEntryPoint entryPoint = new BasicAuthenticationEntryPoint();
        entryPoint.setRealmName("operator");
        return entryPoint;
    }

    /** Used for the operator password and for customers' PINs. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService operators(UpiProperties properties, PasswordEncoder encoder) {
        return new InMemoryUserDetailsManager(User.withUsername(properties.operator().username())
                .password(encoder.encode(properties.operator().password()))
                .roles("OPERATOR")
                .build());
    }
}
