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

package com.lamprism.stoxio.security.authentication.token.jwt;

import com.lamprism.stoxio.config.ConfigReader;
import com.lamprism.stoxio.security.authorization.AuthorizationScope;
import com.lamprism.stoxio.security.authorization.AuthorizationScopeProvider;
import com.lamprism.stoxio.security.token.AuthorizationToken;
import com.lamprism.stoxio.security.token.MetadataAuthorizationToken;
import com.lamprism.stoxio.security.token.RefreshTokenAuthorizationScope;
import com.lamprism.stoxio.security.token.TokenSubject;
import com.lamprism.stoxio.security.token.TokenSubjectProvider;
import com.lamprism.stoxio.security.token.TokenSubjectSignKeyProvider;
import com.lamprism.stoxio.security.token.TokenType;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtBuilder;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Service;
import space.lingu.NonNull;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

/**
 * @author RollW
 */
@Service
public class RefreshJwtAuthorizationTokenProvider extends AbstractJwtAuthorizationTokenProvider {
    public static final String FIELD_PERMITTED_SCOPES = "permitted_scopes";

    public RefreshJwtAuthorizationTokenProvider(ConfigReader configReader, AuthorizationScopeProvider authorizationScopeProvider,
                                                TokenSubjectProvider tokenSubjectProvider) {
        super(configReader, authorizationScopeProvider, tokenSubjectProvider);
    }

    @Override
    protected void buildJwt(@NonNull TokenSubject subject,
                            @NonNull TokenSubjectSignKeyProvider tokenSubjectSignKeyProvider,
                            @NonNull String tokenId,
                            @NonNull TokenType tokenType,
                            @NonNull Duration expiryDuration,
                            @NonNull Collection<? extends AuthorizationScope> authorizedScopes,
                            @NonNull JwtBuilder builder) {
        // To avoid using refresh token to access resources, the authorized scopes of
        // refresh token only contains the scope of refresh token. The permitted scopes
        // contains the scopes that the access token can have.
        builder.claim(FIELD_AUTHORIZED_SCOPES, List.of(RefreshTokenAuthorizationScope.INSTANCE.getScope()));
        builder.claim(FIELD_TOKEN_ID, tokenId);
        builder.claim(FIELD_PERMITTED_SCOPES, authorizedScopes.stream()
                .map(AuthorizationScope::getScope)
                .toList());
    }

    @Override
    protected MetadataAuthorizationToken constructMetadataAuthorizationToken(
            @NonNull AuthorizationToken token,
            @NonNull TokenType tokenType,
            @NonNull TokenSubject subject,
            @NonNull String tokenId,
            @NonNull List<? extends AuthorizationScope> authorizedScopes,
            @NonNull OffsetDateTime expirationTime,
            @NonNull Jws<Claims> jws) {
        Claims payload = jws.getPayload();
        List<String> permittedScopes = payload.get(FIELD_PERMITTED_SCOPES, List.class);
        List<AuthorizationScope> permittedAuthorizationScopes = authorizationScopeProvider.findScopes(permittedScopes);
        return new SimpleRefreshMetadataAuthorizationToken(
                token, subject, tokenId, authorizedScopes,
                permittedAuthorizationScopes,
                expirationTime
        );
    }

    @Override
    public boolean supports(@NotNull TokenType tokenType) {
        return tokenType == TokenType.REFRESH;
    }
}
