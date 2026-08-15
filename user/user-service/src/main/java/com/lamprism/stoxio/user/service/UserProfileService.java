package com.lamprism.stoxio.user.service;

import com.lamprism.stoxio.user.AttributedUser;
import com.lamprism.stoxio.user.UserOperator;
import com.lamprism.stoxio.user.UserProvider;
import org.springframework.stereotype.Service;
import tech.rollw.common.web.system.SystemResourceOperatorFactory;

/**
 * Convenience service for self-service profile operations.
 * Delegates to UserOperator for actual mutations.
 *
 * @author RollW
 */
@Service
public class UserProfileService {
    private final UserProvider userProvider;
    private final SystemResourceOperatorFactory<Long> operatorFactory;

    public UserProfileService(UserProvider userProvider,
                              SystemResourceOperatorFactory<Long> operatorFactory) {
        this.userProvider = userProvider;
        this.operatorFactory = operatorFactory;
    }

    public AttributedUser changePassword(long userId, String oldPassword, String newPassword) {
        var user = userProvider.getUser(userId);
        var operator = (UserOperator) operatorFactory.createResourceOperator(
                new com.lamprism.stoxio.user.SimpleUserTrait(userId), true);
        operator.setPassword(oldPassword, newPassword);
        operator.update();
        return userProvider.getUser(userId);
    }

    public AttributedUser updateEmail(long userId, String email) {
        var user = userProvider.getUser(userId);
        var operator = (UserOperator) operatorFactory.createResourceOperator(
                new com.lamprism.stoxio.user.SimpleUserTrait(userId), true);
        operator.setEmail(email);
        operator.update();
        return userProvider.getUser(userId);
    }

    public AttributedUser updateUsername(long userId, String username) {
        var user = userProvider.getUser(userId);
        var operator = operatorFactory.createResourceOperator(user, true)
                .cast(UserOperator.class);
        operator.rename(username);
        operator.update();
        return userProvider.getUser(userId);
    }

    public AttributedUser resetPassword(long userId, String password) {
        var user = userProvider.getUser(userId);
        var operator = operatorFactory.createResourceOperator(user, true)
                .cast(UserOperator.class);
        operator.setPassword(password);
        operator.update();
        return userProvider.getUser(userId);
    }
}
