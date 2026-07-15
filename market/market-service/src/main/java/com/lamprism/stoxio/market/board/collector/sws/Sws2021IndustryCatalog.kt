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
        val sinaNodeCode: String,
    )

    private val INDUSTRIES = listOf(
        Industry("801010", "农林牧渔", "sw_nlmy"),
        Industry("801030", "基础化工", "sw_jchg"),
        Industry("801040", "钢铁", "sw_gt"),
        Industry("801050", "有色金属", "sw_ysjs"),
        Industry("801080", "电子", "sw_dz"),
        Industry("801110", "家用电器", "sw_jydq"),
        Industry("801120", "食品饮料", "sw_spyl"),
        Industry("801130", "纺织服饰", "sw_fzfs"),
        Industry("801140", "轻工制造", "sw_qgzz"),
        Industry("801150", "医药生物", "sw_yysw"),
        Industry("801160", "公用事业", "sw_gysy"),
        Industry("801170", "交通运输", "sw_jtys"),
        Industry("801180", "房地产", "sw_fdc"),
        Industry("801200", "商贸零售", "sw_smls"),
        Industry("801210", "社会服务", "sw_shfw"),
        Industry("801230", "综合", "sw_zh"),
        Industry("801710", "建筑材料", "sw_jzcl"),
        Industry("801720", "建筑装饰", "sw_jzzs"),
        Industry("801730", "电力设备", "sw_dlsb"),
        Industry("801740", "国防军工", "sw_gfjg"),
        Industry("801750", "计算机", "sw_jsj"),
        Industry("801760", "传媒", "sw_cm"),
        Industry("801770", "通信", "sw_tx"),
        Industry("801780", "银行", "sw_yx"),
        Industry("801790", "非银金融", "sw_fyjr"),
        Industry("801880", "汽车", "sw_qc"),
        Industry("801890", "机械设备", "sw_jxsb"),
        Industry("801950", "煤炭", "sw_mt"),
        Industry("801960", "石油石化", "sw_sysh"),
        Industry("801970", "环保", "sw_hb"),
        Industry("801980", "美容护理", "sw_mrhl"),
    )
}
