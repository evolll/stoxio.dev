/*
 * Copyright (C) 2024-2026 Lamprism
 */

package com.lamprism.stoxio.portfolio;

import tech.rollw.common.web.ErrorCode;
import tech.rollw.common.web.ErrorCodeFinder;
import tech.rollw.common.web.ErrorCodeMessageProvider;

import java.util.List;

/**
 * Error codes for the portfolio module.
 *
 * @author RollW
 */
public enum PortfolioErrorCode implements ErrorCode, ErrorCodeFinder, ErrorCodeMessageProvider {
    ERROR_HOLDING_NOT_FOUND("P5001", 404),
    ERROR_DUPLICATE_WATCH("P5002", 409),
    ERROR_INSUFFICIENT_QUANTITY("P5003", 400),
    ERROR_INSTRUMENT_NOT_HOLDABLE("P5004", 400),
    ERROR_PRICE_UNAVAILABLE("P5005", 400),
    ERROR_NOT_TRADING_DAY("P5006", 400),
    ERROR_TRADE_NOT_FOUND("P5007", 404),
    ERROR_FX_RATE_UNAVAILABLE("P5008", 400),
    ERROR_INVALID_TRADE_REQUEST("P5009", 400),
    ERROR_INVALID_PORTFOLIO_EVENT("P5010", 400),
    ERROR_INVALID_FEE("P5011", 400),
    ERROR_TRADE_RESTRICTED("P5012", 400),
    ERROR_INVESTMENT_PLAN_NOT_FOUND("P5013", 404),
    ERROR_INVALID_INVESTMENT_PLAN("P5014", 400),
    ERROR_UNSUPPORTED_INVESTMENT_PLAN_INSTRUMENT("P5015", 400),
    ERROR_INVALID_INVESTMENT_PLAN_STATUS("P5016", 400),
    ;

    private final String value;
    private final int status;

    PortfolioErrorCode(String value, int status) {
        this.value = value;
        this.status = status;
    }

    PortfolioErrorCode(String value) {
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
        return "PortfolioError: %s, code: %s".formatted(name(), getCode());
    }

    public static ErrorCodeFinder getFinderInstance() {
        return ERROR_HOLDING_NOT_FOUND;
    }
}
