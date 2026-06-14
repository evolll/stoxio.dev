package com.lamprism.stoxio.security.authorization.adapter;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.expression.TypeLocator;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionOperations;
import org.springframework.security.core.Authentication;

/**
 * @author RollW
 */
public class ScopeBasedMethodSecurityExpressionHandler extends
        DefaultMethodSecurityExpressionHandler {
    private TypeLocator typeLocator;

    public ScopeBasedMethodSecurityExpressionHandler() {
    }

    @Override
    protected MethodSecurityExpressionOperations createSecurityExpressionRoot(
            Authentication authentication, MethodInvocation invocation) {
        ScopeBasedMethodSecurityExpressionRoot root =
                new ScopeBasedMethodSecurityExpressionRoot(authentication);
        root.setPermissionEvaluator(getPermissionEvaluator());
        root.setTrustResolver(getTrustResolver());
        root.setRoleHierarchy(getRoleHierarchy());
        root.setDefaultRolePrefix(getDefaultRolePrefix());
        root.setThis(invocation.getThis());
        return root;
    }

    public TypeLocator getTypeLocator() {
        return typeLocator;
    }

    public void setTypeLocator(TypeLocator typeLocator) {
        this.typeLocator = typeLocator;
    }
}
