/*
 * Copyright (C) 2024-2026 Lamprism
 */

package com.lamprism.stoxio.market;

import tech.rollw.common.web.ErrorCode;
import tech.rollw.common.web.ErrorCodeFinder;
import tech.rollw.common.web.ErrorCodeMessageProvider;

import java.util.List;

/**
 * Error codes for the market module.
 *
 * @author RollW
 */
public enum MarketErrorCode implements ErrorCode, ErrorCodeFinder, ErrorCodeMessageProvider {
    ERROR_INSTRUMENT_NOT_FOUND("M2001", 404),
    ERROR_SOURCE_UNAVAILABLE("M2002", 503),
    ERROR_MACRO_SOURCE_UNAVAILABLE("M2003", 503),
    ERROR_INVALID_INSTRUMENT_ID("M2004", 400),
    ERROR_MARKET_DATA_NOT_FOUND("M2005", 404),
    ERROR_NON_TRADING_DAY("M2006", 400),
    ERROR_INVALID_DATE_RANGE("M2007", 400),
    ;

    private final String value;
    private final int status;

    MarketErrorCode(String value, int status) {
        this.value = value;
        this.status = status;
    }

    MarketErrorCode(String value) {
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
        return "MarketError: %s, code: %s".formatted(name(), getCode());
    }

    public static ErrorCodeFinder getFinderInstance() {
        return ERROR_INSTRUMENT_NOT_FOUND;
    }
}
