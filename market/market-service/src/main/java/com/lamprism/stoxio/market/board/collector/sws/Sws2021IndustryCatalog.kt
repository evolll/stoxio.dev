package com.lamprism.stoxio.market.board.collector.sws

/**
 * Shenwan 2021 first-level industry index codes published by SWS Research.
 *
 * @author RollW
 */
object Sws2021IndustryCatalog {

    fun industries(): List<Industry> = INDUSTRIES

    data class Industry(
        val code: String,
        val name: String,
    )

    private val INDUSTRIES = listOf(
        Industry("801010", "农林牧渔"),
        Industry("801030", "基础化工"),
        Industry("801040", "钢铁"),
        Industry("801050", "有色金属"),
        Industry("801080", "电子"),
        Industry("801110", "家用电器"),
        Industry("801120", "食品饮料"),
        Industry("801130", "纺织服饰"),
        Industry("801140", "轻工制造"),
        Industry("801150", "医药生物"),
        Industry("801160", "公用事业"),
        Industry("801170", "交通运输"),
        Industry("801180", "房地产"),
        Industry("801200", "商贸零售"),
        Industry("801210", "社会服务"),
        Industry("801230", "综合"),
        Industry("801710", "建筑材料"),
        Industry("801720", "建筑装饰"),
        Industry("801730", "电力设备"),
        Industry("801740", "国防军工"),
        Industry("801750", "计算机"),
        Industry("801760", "传媒"),
        Industry("801770", "通信"),
        Industry("801780", "银行"),
        Industry("801790", "非银金融"),
        Industry("801880", "汽车"),
        Industry("801890", "机械设备"),
        Industry("801950", "煤炭"),
        Industry("801960", "石油石化"),
        Industry("801970", "环保"),
        Industry("801980", "美容护理"),
    )
}
