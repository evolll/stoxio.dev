/*
 * Copyright (C) 2024-2026 Lamprism
 *
 * ErrorCode chain configuration.
 */

package com.lamprism.stoxio.server.web.configuration;

import com.lamprism.stoxio.common.StoxioErrorCode;
import com.lamprism.stoxio.market.MarketErrorCode;
import com.lamprism.stoxio.market.news.error.NewsErrorCode;
import com.lamprism.stoxio.portfolio.PortfolioErrorCode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tech.rollw.common.web.ErrorCodeFinderChain;

/**
 * Wires the {@link ErrorCodeFinderChain} that resolves error codes from all stoxio modules.
 * The chain order matters: the first finder that returns a non-null result wins.
 *
 * @author RollW
 */
@Configuration
public class ErrorCodeConfiguration {

    @Bean
    public ErrorCodeFinderChain errorCodeFinderChain() {
        return ErrorCodeFinderChain.start(
                StoxioErrorCode.getFinderInstance(),
                MarketErrorCode.getFinderInstance(),
                PortfolioErrorCode.getFinderInstance(),
                NewsErrorCode.getFinderInstance()
        );
    }
}
