package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.PortfolioPosition
import com.lamprism.stoxio.portfolio.PortfolioPositionPricingStatus
import com.lamprism.stoxio.portfolio.ProfitLoss
import java.math.BigDecimal

/**
 * @author RollW
 */
data class PortfolioPositionView(
    val instrumentId: String,
    val name: String,
    val quantity: BigDecimal,
    val costPrice: Money,
    val lastPrice: Money,
    val marketValue: Money,
    val today: ProfitLoss,
    val total: ProfitLoss,
    val pricingStatus: PortfolioPositionPricingStatus,
) {
    companion object {

        @JvmStatic
        fun from(position: PortfolioPosition): PortfolioPositionView = PortfolioPositionView(
            instrumentId = position.instrumentId.canonical,
            name = position.name,
            quantity = position.quantity,
            costPrice = position.costPrice,
            lastPrice = position.lastPrice,
            marketValue = position.marketValue,
            today = position.today,
            total = position.total,
            pricingStatus = position.pricingStatus,
        )
    }
}
