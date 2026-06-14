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

package com.lamprism.stoxio.security.authentication.token;

import com.lamprism.stoxio.security.authorization.hierarchy.AuthorizationScopeHierarchy;
import com.lamprism.stoxio.security.token.AuthorizationTokenManagerService;
import com.lamprism.stoxio.security.token.AuthorizationTokenProvider;
import com.lamprism.stoxio.security.token.DelegateTokenSubjectSignKeyProvider;
import com.lamprism.stoxio.security.token.FactoryTokenSubjectProvider;
import com.lamprism.stoxio.security.token.InMemoryRevokeTokenStorage;
import com.lamprism.stoxio.security.token.InheritedAuthorizationScopeHierarchyProvider;
import com.lamprism.stoxio.security.token.InheritedAuthorizationScopeProvider;
import com.lamprism.stoxio.security.token.RevokeTokenStorage;
import com.lamprism.stoxio.security.token.TokenSubject;
import com.lamprism.stoxio.security.token.TokenSubjectProvider;
import com.lamprism.stoxio.security.token.TokenSubjectScopeProvider;
import com.lamprism.stoxio.security.token.UserTokenSubject;
import com.lamprism.stoxio.user.UserProvider;
import com.lamprism.stoxio.user.UserSignatureProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * @author RollW
 */
@Configuration
public class AuthorizationTokenConfiguration {

    @Bean
    public FactoryTokenSubjectProvider factoryTokenSubjectProvider(List<TokenSubject.Factory> factories) {
        return new FactoryTokenSubjectProvider(factories);
    }

    @Bean
    public UserTokenSubject.Factory userTokenSubjectProvider(UserProvider userProvider) {
        return new UserTokenSubject.Factory(userProvider);
    }

    @Bean
    public DelegateTokenSubjectSignKeyProvider delegateTokenSignKeyProvider(UserSignatureProvider userSignatureProvider) {
        return new DelegateTokenSubjectSignKeyProvider(userSignatureProvider);
    }

    @Bean
    public InMemoryRevokeTokenStorage inMemoryTokenRevokeStorage() {
        return new InMemoryRevokeTokenStorage();
    }

    @Bean
    public AuthorizationTokenManagerService authorizationTokenManager(List<AuthorizationTokenProvider> authorizationTokenProviders,
                                                                      RevokeTokenStorage revokeTokenStorage,
                                                                      AuthorizationScopeHierarchy authorizationScopeHierarchy) {
        return new AuthorizationTokenManagerService(authorizationTokenProviders, revokeTokenStorage, authorizationScopeHierarchy);
    }


    @Bean
    public InheritedAuthorizationScopeHierarchyProvider inheritedAuthorizationScopeHierarchyProvider(
            TokenSubjectProvider tokenSubjectProvider,
            TokenSubjectScopeProvider tokenSubjectScopeProvider) {
        return new InheritedAuthorizationScopeHierarchyProvider(tokenSubjectProvider, tokenSubjectScopeProvider);
    }

    @Bean
    public InheritedAuthorizationScopeProvider inheritedAuthorizationScopeProvider() {
        return new InheritedAuthorizationScopeProvider();
    }

}
