// FILE: src/main/java/com/cleanguard/config/SecurityConfig.java
package com.cleanguard.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The project uses its own manual session-based login (LoginController),
 * not Spring Security's built-in authentication. Spring Security is on the
 * classpath (starter-security), so without this config it auto-generates a
 * login form and intercepts POST /login before it ever reaches
 * LoginController — breaking the custom login. This config disables that
 * default behavior and only supplies the BCryptPasswordEncoder bean that
 * LoginController/SignupController already depend on.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .csrf(csrf -> csrf.disable())
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .logout(logout -> logout.disable());
        return http.build();
    }
}