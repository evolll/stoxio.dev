package com.lamprism.stoxio.security.authorization.adapter

import com.lamprism.stoxio.security.authorization.AuthorizationScope
import org.springframework.security.access.expression.SecurityExpressionRoot
import org.springframework.security.access.expression.method.MethodSecurityExpressionOperations
import org.springframework.security.core.Authentication

/**
 * @author RollW
 */
class ScopeBasedMethodSecurityExpressionRoot(
    authentication: Authentication
) : SecurityExpressionRoot<Authentication>({ authentication }, authentication),
    MethodSecurityExpressionOperations {

    fun hasScope(scope: AuthorizationScope): Boolean {
        return hasScope(scope.scope)
    }

    fun hasScope(scope: String): Boolean {
        return hasAuthority(scope)
    }

    fun hasAnyScope(vararg scopes: AuthorizationScope): Boolean {
        return scopes.any { hasScope(it) }
    }

    fun hasScopes(vararg scopes: AuthorizationScope): Boolean {
        return scopes.all { hasScope(it) }
    }

    private var filterObject: Any? = null
    private var returnObject: Any? = null
    private var target: Any? = null

    override fun setFilterObject(obj: Any) {
        this.filterObject = obj
    }

    override fun getFilterObject(): Any {
        return filterObject!!
    }

    override fun setReturnObject(obj: Any?) {
        this.returnObject = obj
    }

    override fun getReturnObject(): Any? {
        return returnObject
    }

    override fun getThis(): Any? {
        return target
    }

    fun setThis(target: Any?) {
        this.target = target
    }
}
