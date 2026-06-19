/*
 * Copyright (C) 2024-2026 Lamprism
 *
 * Stoxio-specific error codes not covered by the web-common library or domain modules.
 * Domain codes live in their respective modules:
 * - MarketErrorCode (market-api)
 * - PortfolioErrorCode (portfolio-api)
 * - NewsErrorCode (market-api)
 * Generic codes come from tech.rollw.common.web.CommonErrorCode, AuthErrorCode, UserErrorCode.
 */

package com.lamprism.stoxio.common;

import tech.rollw.common.web.ErrorCode;
import tech.rollw.common.web.ErrorCodeFinder;
import tech.rollw.common.web.ErrorCodeMessageProvider;

import java.util.List;

/**
 * Common stoxio error codes for rate limiting, user, and security errors
 * that don't have equivalents in the web-common library.
 *
 * @author RollW
 */
public enum StoxioErrorCode implements ErrorCode, ErrorCodeFinder, ErrorCodeMessageProvider {
    ERROR_TOO_MANY_REQUESTS("C1005", 429),
    ERROR_GENERATION_IN_PROGRESS("C1006", 409),

    ERROR_USERNAME_TAKEN("U3003", 409),
    ERROR_EMAIL_TAKEN("U3004", 409),

    ERROR_BAD_CREDENTIALS("S4001", 401),
    ERROR_TOKEN_INVALID("S4002", 401),
    ;

    private final String value;
    private final int status;

    StoxioErrorCode(String value, int status) {
        this.value = value;
        this.status = status;
    }

    StoxioErrorCode(String value) {
        this.value = value;
        this.status = 403;
    }

    @Override
    public String getCode() {
        return value;
    }

    @Override
    public String getName() {
        return name();
    }

    @Override
    public boolean success() {
        return false;
    }

    @Override
    public int getStatus() {
        return status;
    }

    @Override
    public ErrorCode fromThrowable(Throwable e, ErrorCode defaultErrorCode) {
        return null;
    }

    @Override
    public ErrorCode findErrorCode(String codeValue) {
        return ErrorCodeFinder.from(values(), codeValue);
    }

    private static final List<ErrorCode> CODES = List.of(values());

    @Override
    public List<ErrorCode> listErrorCodes() {
        return CODES;
    }

    @Override
    public String toString() {
        return "StoxioError: %s, code: %s".formatted(name(), getCode());
    }

    public static ErrorCodeFinder getFinderInstance() {
        return ERROR_TOO_MANY_REQUESTS;
    }
}
