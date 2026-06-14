/*
 * Copyright (C) 2024-2026 Lamprism
 */

package com.lamprism.stoxio.market.news.error;

import tech.rollw.common.web.ErrorCode;
import tech.rollw.common.web.ErrorCodeFinder;
import tech.rollw.common.web.ErrorCodeMessageProvider;

import java.util.List;

/**
 * Error codes for the market news subdomain.
 *
 * @author RollW
 */
public enum NewsErrorCode implements ErrorCode, ErrorCodeFinder, ErrorCodeMessageProvider {
    ERROR_NEWS_SOURCE_UNAVAILABLE("N6001", 503),
    ;

    private final String value;
    private final int status;

    NewsErrorCode(String value, int status) {
        this.value = value;
        this.status = status;
    }

    NewsErrorCode(String value) {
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
        return "NewsError: %s, code: %s".formatted(name(), getCode());
    }

    public static ErrorCodeFinder getFinderInstance() {
        return ERROR_NEWS_SOURCE_UNAVAILABLE;
    }
}
