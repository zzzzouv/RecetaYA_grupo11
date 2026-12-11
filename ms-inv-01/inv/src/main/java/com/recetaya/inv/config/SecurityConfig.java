package com.recetaya.inv.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.DispatcherType;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Bean
    public SecretKey secretKey() {

        byte[] keyBytes = jwtSecret.getBytes(
                StandardCharsets.UTF_8
        );

        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                "La clave JWT debe tener al menos 32 bytes"
            );
        }

        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey secretKey) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        decoder.setJwtValidator(
            JwtValidators.createDefaultWithIssuer("recetaya-auth")
        );

        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("rol");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter authenticationConverter =
                new JwtAuthenticationConverter();

        authenticationConverter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return authenticationConverter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session -> session
                .sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(
                    DispatcherType.ERROR
                ).permitAll()
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/inventario/medicamentos",
                    "/api/inventario/medicamentos/*"
                ).hasAnyRole("MEDICO", "FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/inventario/medicamentos"
                ).hasRole("FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/inventario/sucursales",
                    "/api/inventario/sucursales/*"
                ).hasAnyRole("MEDICO", "FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/inventario/sucursales"
                ).hasRole("FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/inventario/medicamentos/*",
                    "/api/inventario/sucursales/*"
                ).hasRole("FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.DELETE,
                    "/api/inventario/medicamentos/*",
                    "/api/inventario/sucursales/*"
                ).hasRole("FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/inventario/stock/sucursal/*"
                ).hasAnyRole("MEDICO", "FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/inventario/stock"
                ).hasRole("FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/inventario/reservas"
                ).hasAnyRole("MEDICO", "SERVICIO_RESERVAS")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/inventario/reservas",
                    "/api/inventario/reservas/receta/*"
                ).hasRole("FARMACEUTICO")

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/inventario/reservas/receta/*/dispensar"
                ).hasRole("FARMACEUTICO")

                .anyRequest().denyAll()
            )

            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                    .jwtAuthenticationConverter(
                        jwtAuthenticationConverter()
                    )
                )
            );

        return http.build();
    }
}
