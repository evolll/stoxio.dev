/*
 * Copyright (C) 2023-2025 RollW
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

package com.lamprism.stoxio.security.authorization.configuration;

import com.lamprism.stoxio.security.authorization.AuthorizationScopeProvider;
import com.lamprism.stoxio.security.authorization.AuthorizationScopeSupplier;
import com.lamprism.stoxio.security.authorization.CompositedAuthorizationScopeProvider;
import com.lamprism.stoxio.security.authorization.RoleBasedAuthorizationScope;
import com.lamprism.stoxio.security.authorization.SupplierBasedAuthorizationScopeProvider;
import com.lamprism.stoxio.security.authorization.hierarchy.AuthorizationScopeHierarchyProvider;
import com.lamprism.stoxio.security.authorization.hierarchy.AuthorizationScopeHierarchyService;
import com.lamprism.stoxio.security.authorization.hierarchy.LineAuthorizationScopeHierarchyProvider;
import com.lamprism.stoxio.security.token.RefreshTokenAuthorizationScope;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.List;

/**
 * @author RollW
 */
@Configuration
public class AuthorizationScopeConfiguration {

    @Bean
    public List<AuthorizationScopeSupplier> authorizationScopeSuppliers() {
        return List.of(
                RoleBasedAuthorizationScope.USER
        );
    }

    @Bean
    public LineAuthorizationScopeHierarchyProvider lineAuthorizationScopeHierarchyProvider() {
        return new LineAuthorizationScopeHierarchyProvider();
    }

    @Bean
    @Primary
    public CompositedAuthorizationScopeProvider compositedAuthorizationScopeProvider(List<AuthorizationScopeProvider> authorizationScopeProviders) {
        return new CompositedAuthorizationScopeProvider(authorizationScopeProviders);
    }

    @Bean
    public SupplierBasedAuthorizationScopeProvider supplierBasedAuthorizationScopeProvider(List<AuthorizationScopeSupplier> suppliers) {
        return new SupplierBasedAuthorizationScopeProvider(suppliers);
    }

    @Bean
    public RefreshTokenAuthorizationScope refreshTokenAuthorizationScope() {
        return RefreshTokenAuthorizationScope.INSTANCE;
    }

    @Bean
    public AuthorizationScopeHierarchyService authorizationScopeHierarchyService(
            List<AuthorizationScopeHierarchyProvider> authorizationScopeHierarchyProviders) {
        return new AuthorizationScopeHierarchyService(authorizationScopeHierarchyProviders);
    }
}
