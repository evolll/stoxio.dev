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
        val sinaLevelOneNodeCode: String,
    )

    private val INDUSTRIES = listOf(
        Industry("801010", "农林牧渔", "sw1_110000"),
        Industry("801030", "基础化工", "sw1_220000"),
        Industry("801040", "钢铁", "sw1_230000"),
        Industry("801050", "有色金属", "sw1_240000"),
        Industry("801080", "电子", "sw1_270000"),
        Industry("801110", "家用电器", "sw1_330000"),
        Industry("801120", "食品饮料", "sw1_340000"),
        Industry("801130", "纺织服饰", "sw1_350000"),
        Industry("801140", "轻工制造", "sw1_360000"),
        Industry("801150", "医药生物", "sw1_370000"),
        Industry("801160", "公用事业", "sw1_410000"),
        Industry("801170", "交通运输", "sw1_420000"),
        Industry("801180", "房地产", "sw1_430000"),
        Industry("801200", "商贸零售", "sw1_450000"),
        Industry("801210", "社会服务", "sw1_460000"),
        Industry("801230", "综合", "sw1_510000"),
        Industry("801710", "建筑材料", "sw1_610000"),
        Industry("801720", "建筑装饰", "sw1_620000"),
        Industry("801730", "电力设备", "sw1_630000"),
        Industry("801740", "国防军工", "sw1_650000"),
        Industry("801750", "计算机", "sw1_710000"),
        Industry("801760", "传媒", "sw1_720000"),
        Industry("801770", "通信", "sw1_730000"),
        Industry("801780", "银行", "sw1_480000"),
        Industry("801790", "非银金融", "sw1_490000"),
        Industry("801880", "汽车", "sw1_280000"),
        Industry("801890", "机械设备", "sw1_640000"),
        Industry("801950", "煤炭", "sw1_740000"),
        Industry("801960", "石油石化", "sw1_750000"),
        Industry("801970", "环保", "sw1_760000"),
        Industry("801980", "美容护理", "sw1_770000"),
    )
}
