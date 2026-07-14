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

package com.lamprism.stoxio.user.service;

import com.lamprism.stoxio.user.AttributedUser;
import com.lamprism.stoxio.user.AttributedUserDetails;
import com.lamprism.stoxio.user.Role;
import com.lamprism.stoxio.user.UserManageService;
import com.lamprism.stoxio.user.UserProvider;
import com.lamprism.stoxio.user.UserDataRevision;
import com.lamprism.stoxio.user.UserSearchService;
import com.lamprism.stoxio.user.UserSignatureProvider;
import com.lamprism.stoxio.user.UserStatus;
import com.lamprism.stoxio.user.UserTrait;
import com.lamprism.stoxio.user.UserViewException;
import com.lamprism.stoxio.user.event.NewUserCreatedEvent;
import com.lamprism.stoxio.user.filter.UserFilteringInfo;
import com.lamprism.stoxio.user.filter.UserFilteringInfoType;
import com.lamprism.stoxio.user.filter.UserInfoFilter;
import com.lamprism.stoxio.user.repository.UserEntity;
import com.lamprism.stoxio.user.repository.UserRepository;
import com.lamprism.stoxio.common.data.Page;
import com.lamprism.stoxio.common.data.PageRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import space.lingu.NonNull;
import tech.rollw.common.web.ErrorCode;
import tech.rollw.common.web.UserErrorCode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * @author RollW
 */
@Service
public class UserServiceImpl implements UserSignatureProvider,
        UserManageService, UserSearchService, UserProvider {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserInfoFilter userInfoFilter;
    private final ApplicationEventPublisher eventPublisher;
    private final UserDataRevision userDataRevision;

    public UserServiceImpl(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           UserInfoFilter userInfoFilter,
                           ApplicationEventPublisher eventPublisher,
                           UserDataRevision userDataRevision) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.userInfoFilter = userInfoFilter;
        this.eventPublisher = eventPublisher;
        this.userDataRevision = userDataRevision;
    }

    @Override
    public String getSignature(long userId) {
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return null;
        }
        // TODO: custom config
        return "LamprayUserSignature-" + user.getPassword();
    }

    @Override
    public AttributedUser createUser(String username, String password,
                                     String email, Role role, boolean enable) {
        if (userRepository.isExistByUsername(username)) {
            throw new UserViewException(UserErrorCode.ERROR_USER_EXISTED);
        }
        if (userRepository.isExistByEmail(email)) {
            throw new UserViewException(UserErrorCode.ERROR_EMAIL_EXISTED);
        }
        validate(username, password, email);

        Instant time = Instant.now();
        UserEntity user = UserEntity.builder()
                .setUsername(username)
                .setPassword(passwordEncoder.encode(password))
                .setRole(role)
                .setStatus(enable ? UserStatus.ACTIVE : UserStatus.DISABLED)
                .setRegisteredAt(time)
                .setUpdateTime(time)
                .setEmail(email)
                .build();
        UserEntity inserted = userRepository.save(user);
        NewUserCreatedEvent newUserCreatedEvent = new NewUserCreatedEvent(inserted);
        eventPublisher.publishEvent(newUserCreatedEvent);
        return inserted;
    }

    @Override
    @Transactional
    public AttributedUser setUserStatus(long userId, UserStatus status) {
        UserEntity user = userRepository.findByIdForUpdate(userId);
        if (user == null) {
            throw new UserViewException(UserErrorCode.ERROR_USER_NOT_EXIST);
        }
        user.setStatus(status);
        userDataRevision.advanceLocked(userId);
        return userRepository.save(user);
    }

    @Override
    @Transactional
    public AttributedUser setUserRole(long userId, Role role) {
        UserEntity user = userRepository.findByIdForUpdate(userId);
        if (user == null) {
            throw new UserViewException(UserErrorCode.ERROR_USER_NOT_EXIST);
        }
        user.setRole(role);
        userDataRevision.advanceLocked(userId);
        return userRepository.save(user);
    }

    private void validate(String username,
                          String password,
                          String email) {
        List<UserFilteringInfo> filteringInfos = List.of(
                new UserFilteringInfo(username, UserFilteringInfoType.USERNAME),
                new UserFilteringInfo(password, UserFilteringInfoType.PASSWORD),
                new UserFilteringInfo(email, UserFilteringInfoType.EMAIL)
        );
        for (UserFilteringInfo filteringInfo : filteringInfos) {
            ErrorCode errorCode = userInfoFilter.filter(filteringInfo);
            if (errorCode.failed()) {
                throw new UserViewException(errorCode);
            }
        }
    }

    @Override
    public AttributedUserDetails getUser(long userId) throws UserViewException {
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            throw new UserViewException(UserErrorCode.ERROR_USER_NOT_EXIST);
        }
        return user.lock();
    }

    @Override
    public AttributedUserDetails getUser(String username) throws UserViewException {
        UserEntity user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            throw new UserViewException(UserErrorCode.ERROR_USER_NOT_EXIST);
        }
        return user.lock();
    }

    @Override
    public AttributedUserDetails getUserByEmail(String email) throws UserViewException {
        UserEntity user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            throw new UserViewException(UserErrorCode.ERROR_USER_NOT_EXIST);
        }
        return user.lock();
    }

    @Override
    public AttributedUserDetails getUser(UserTrait userTrait)
            throws UserViewException {
        return getUser(userTrait.getUserId());
    }

    @Override
    public Page<AttributedUser> listUsers(@NonNull PageRequest pageRequest) {
        return toUserPage(userRepository.findAllPaged(pageRequest));
    }

    @Override
    public Page<AttributedUser> findUsers(@NonNull String keyword,
                                          @NonNull PageRequest pageRequest) {
        return toUserPage(userRepository.searchBy(keyword, pageRequest));
    }

    private Page<AttributedUser> toUserPage(Page<UserEntity> page) {
        return new Page<>(
                page.getContent().stream()
                        .map(user -> (AttributedUser) user)
                        .toList(),
                page.getPage(),
                page.getSize(),
                page.getTotal()
        );
    }

    @Override
    public List<AttributedUser> findUsers(List<Long> ids) {
        return Collections.unmodifiableList(
                userRepository.findAllById(ids)
        );
    }
}
