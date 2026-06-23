/*
 * Copyright (C) 2023-2026 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.lamprism.stoxio.server.web.configuration;

import com.lamprism.stoxio.config.ConfigReader;
import com.lamprism.stoxio.security.authentication.adapter.PreUserAuthenticationProvider;
import com.lamprism.stoxio.security.authentication.adapter.TokenBasedAuthenticationProvider;
import com.lamprism.stoxio.security.authorization.PrivilegedUserProvider;
import com.lamprism.stoxio.security.authorization.hierarchy.AuthorizationScopeHierarchy;
import com.lamprism.stoxio.security.token.AuthorizationTokenManager;
import com.lamprism.stoxio.security.token.TokenSubjectSignKeyProvider;
import com.lamprism.stoxio.server.web.configuration.compenent.WebDelegateSecurityHandler;
import com.lamprism.stoxio.server.web.configuration.filter.ApiContextInitializeFilter;
import com.lamprism.stoxio.server.web.configuration.filter.CorsConfigFilter;
import com.lamprism.stoxio.server.web.configuration.filter.TokenAuthenticationFilter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.core.GrantedAuthorityDefaults;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.firewall.ExceptionResolveRequestRejectedHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

/**
 * @author RollW
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfiguration {
    private final ConfigReader configReader;

    public WebSecurityConfiguration(@Qualifier("localConfigProvider") ConfigReader configReader) {
        this.configReader = configReader;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity security,
                                                   CorsConfigFilter corsConfigFilter,
                                                   TokenAuthenticationFilter tokenAuthenticationFilter,
                                                   ApiContextInitializeFilter apiContextInitializeFilter,
                                                   AuthenticationEntryPoint authenticationEntryPoint,
                                                   AccessDeniedHandler accessDeniedHandler) throws Exception {
        security.csrf(AbstractHttpConfigurer::disable);
        security.cors(configurer -> configurer
                .configurationSource(corsConfigurationSource())
        );
        security.authorizeHttpRequests(configurer -> configurer
                .requestMatchers(HttpMethod.OPTIONS).permitAll()
                .requestMatchers("/api/{version}/auth/token:refresh").permitAll()
                .requestMatchers("/api/{version}/common/**").permitAll()
                .requestMatchers("/api/{version}/user/login/**").permitAll()
                .requestMatchers("/api/{version}/user/register/**").permitAll()
                .requestMatchers("/api/{version}/admin/**").hasAnyAuthority("role:ADMIN")
                .requestMatchers("/api/**").hasAnyAuthority("USER", "role:USER")
                .anyRequest().permitAll()
        );
        security.exceptionHandling(configurer -> configurer
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
        );
        security.sessionManagement(configurer -> configurer
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
        );

        security.addFilterBefore(tokenAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        security.addFilterAfter(apiContextInitializeFilter, TokenAuthenticationFilter.class);
        security.addFilterBefore(corsConfigFilter, SecurityContextHolderFilter.class);

        return security.build();
    }

    @Bean
    public PreUserAuthenticationProvider preUserAuthenticationProvider(
            PrivilegedUserProvider privilegedUserProvider) {
        return new PreUserAuthenticationProvider(privilegedUserProvider);
    }

    @Bean
    public TokenBasedAuthenticationProvider tokenBasedAuthenticationProvider(
            AuthorizationTokenManager authorizationTokenManager,
            PrivilegedUserProvider privilegedUserProvider,
            TokenSubjectSignKeyProvider tokenSubjectSignKeyProvider,
            AuthorizationScopeHierarchy authorizationScopeHierarchy) {
        return new TokenBasedAuthenticationProvider(
                authorizationTokenManager,
                privilegedUserProvider,
                tokenSubjectSignKeyProvider,
                authorizationScopeHierarchy
        );
    }

    @Bean
    public AuthenticationManager authenticationManager(
            PreUserAuthenticationProvider preUserProvider,
            TokenBasedAuthenticationProvider tokenBasedProvider) {
        return new ProviderManager(List.of(tokenBasedProvider, preUserProvider));
    }

    @Bean
    public CorsConfigFilter corsConfigFilter(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        return new CorsConfigFilter(resolver);
    }

    @Bean
    public TokenAuthenticationFilter tokenAuthenticationFilter(
            AuthenticationManager authenticationManager) {
        return new TokenAuthenticationFilter(authenticationManager);
    }

    @Bean
    public WebDelegateSecurityHandler webDelegateSecurityHandler(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        return new WebDelegateSecurityHandler(resolver);
    }

    @Bean
    public RequestRejectedHandler requestRejectedHandler(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        return new ExceptionResolveRequestRejectedHandler(resolver);
    }

    @Bean
    public GrantedAuthorityDefaults grantedAuthorityDefaults() {
        return new GrantedAuthorityDefaults(""); // removes the "ROLE_" prefix
    }

    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Allow all origins by default for development
        configuration.addAllowedOriginPattern("*");

        configuration.setAllowedMethods(Arrays.stream(HttpMethod.values())
                .map(HttpMethod::name)
                .toList()
        );
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(Duration.of(1, ChronoUnit.MINUTES));

        final UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);

        return source;
    }
}
