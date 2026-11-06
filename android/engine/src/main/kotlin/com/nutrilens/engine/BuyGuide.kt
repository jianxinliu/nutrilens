package com.nutrilens.engine

/**
 * 品类购买标准：按「目的 / 健康 / 效果 / 经济」给选购要点。
 *
 * - 目的：这次买来干什么，用途不同标准不同
 * - 健康：身体负担与营养结构怎么看
 * - 效果：是否兑现包装宣传或你要的结果（含量/配料是否撑得住）
 * - 经济：这份钱是否划算，别为包装或噱头溢价
 *
 * 只讲怎么挑，不评价品牌，不做疾病诊断。
 * 覆盖日常有包装标签的食品；生鲜散装、酒类、保健品不在此库。
 */
data class BuyGuide(
    val id: String,
    /** 展示名，如「巧克力」「液态奶」。 */
    val title: String,
    /** 名称关键词；命中任一词即可（长短语优先由匹配器处理）。 */
    val keywords: List<String>,
    /** 执行标准号提示（不含年份），命中可提高匹配优先级。 */
    val standardHints: List<String> = emptyList(),
    val purpose: String,
    val health: String,
    val effect: String,
    val economy: String
)

object BuyGuideLibrary {

    val all: List<BuyGuide> = listOf(
        // ── 乳品 ──────────────────────────────────────────
        BuyGuide(
            id = "liquid_milk",
            title = "液态奶",
            keywords = listOf("纯牛奶", "灭菌乳", "生牛乳", "全脂奶", "脱脂奶", "低脂奶", "鲜牛奶", "纯奶"),
            standardHints = listOf("GB 25190", "GB 19645"),
            purpose = "补钙与日常饮用选纯奶；当饮料喝的调制乳、奶饮料是另一类，别和纯奶混比。",
            health = "纯牛奶看蛋白质是否达标、是否额外加糖；调制乳/含乳饮料糖和添加剂通常更多。",
            effect = "标「纯牛奶 / 灭菌乳」却蛋白质明显偏低，或配料不只生牛乳时，与宣称可能不符，建议核对标签。",
            economy = "按每 100ml 蛋白质和单价比，不必为「进口」「高端包装」额外买单。"
        ),
        BuyGuide(
            id = "yogurt",
            title = "酸奶",
            keywords = listOf("酸奶", "发酵乳", "希腊酸奶", "酸乳", "乳酸菌饮品"),
            standardHints = listOf("GB 19302"),
            purpose = "当零食解馋、当早餐主食，还是冲蛋白，目标不同：前者看口感，后者看蛋白质与糖。",
            health = "优先看糖是否偏高、是否有活菌标注；风味发酵乳往往更甜，配料也更长。",
            effect = "写「高蛋白」「0蔗糖」时，营养成分表要能对上；活菌宣称也要有对应说明，否则效果难兑现。",
            economy = "按蛋白质单价和净含量比，杯装方便但通常更贵。"
        ),
        BuyGuide(
            id = "cheese",
            title = "奶酪",
            keywords = listOf("奶酪", "芝士", "干酪", "奶酪棒", "再制干酪", "奶油奶酪"),
            standardHints = listOf("GB 5420", "GB 25192"),
            purpose = "涂抹、烘焙、孩子零食还是下酒佐餐，用途不同：零食棒更要控糖钠，烘焙可看融化和风味。",
            health = "天然干酪一般配料更短；再制奶酪/奶酪棒常更高钠、更多添加剂，当零食要控量。",
            effect = "宣传「高钙」「纯奶酪」时，配料应以乳为主，钙与蛋白质数字要能支撑，否则偏营销。",
            economy = "按蛋白质或钙的单价比；独立小包装方便但溢价明显。"
        ),
        BuyGuide(
            id = "milk_drink",
            title = "含乳饮料",
            keywords = listOf("含乳饮料", "乳饮料", "奶饮料", "调制乳", "牛奶饮品", "乳味饮料"),
            standardHints = listOf("GB 25191", "GB/T 21732"),
            purpose = "当甜饮解馋可以，别把它当成「一杯奶」的营养替代。",
            health = "配料水和糖往往靠前，乳含量通常不高；关注糖和是否额外着色香精。",
            effect = "包装大图像奶、名字带「奶」时，核对是否纯奶/灭菌乳；乳饮料冒充纯奶，宣传效果对不上。",
            economy = "按升价比甜饮即可，不必按牛奶蛋白质价去比。"
        ),

        // ── 粮油米面 ──────────────────────────────────────
        BuyGuide(
            id = "rice",
            title = "大米",
            keywords = listOf("大米", "籼米", "粳米", "香米", "五常", "稻花香", "丝苗米"),
            standardHints = listOf("GB/T 1354", "GB/T 19266"),
            purpose = "日常主食要稳定好煮；送礼或尝鲜可看产地与品种，但先确认自己更在意口感还是性价比。",
            health = "正规渠道、防潮防霉比「概念米」更重要；不必迷信「零农残」口号，看贮存与保质期更实际。",
            effect = "若宣传「五常 / 地理标志 / 某品种」，包装标准号与产地信息要能对应，否则宣传可信度下降。",
            economy = "按千克价比，优先看碎米率与新陈；礼盒米通常贵在包装。"
        ),
        BuyGuide(
            id = "cooking_oil",
            title = "食用油",
            keywords = listOf("食用油", "调和油", "花生油", "菜籽油", "菜油", "玉米油", "葵花籽油", "橄榄油", "大豆油", "芝麻油", "香油"),
            standardHints = listOf("GB 2716"),
            purpose = "日常炒菜、凉拌、高温煎炸用途不同：高温更看烟点与稳定性，凉拌可看风味油。",
            health = "选单一原料油更清晰；调和油要看比例是否标明。油整体宜少用，不靠某一种油「治病」。",
            effect = "宣传「初榨 / 冷榨 / 高油酸」时，加工工艺与脂肪酸信息应能对应；名不副实则宣传效果落空。",
            economy = "按升价比，小瓶尝鲜、大桶日常；进口与特殊工艺通常更贵，按用途决定是否值得。"
        ),
        BuyGuide(
            id = "flour_noodles",
            title = "面粉挂面",
            keywords = listOf("小麦粉", "面粉", "挂面", "面条", "意大利面", "通心粉", "龙须面", "刀削面"),
            standardHints = listOf("GB/T 1355", "GB/T 2884", "GB/T 23587"),
            purpose = "蒸煮烙饼用面粉，还是直接煮挂面当主食；用途不同，看筋度与是否额外和盐。",
            health = "普通面粉/挂面盐和添加剂通常不多；手延/风味面馆面可能更高钠，配菜一起算。",
            effect = "标「高筋 / 全麦 / 无添加」时，配料与营养数字要能对应；全麦应能看到全麦粉靠前。",
            economy = "按千克价比；进口意面多为口感溢价，日常可用普通挂面。"
        ),
        BuyGuide(
            id = "oatmeal",
            title = "燕麦谷物",
            keywords = listOf("燕麦", "燕麦片", "即食燕麦", "谷物麦片", "早餐麦片", "玉米片", "granola", "麦片"),
            standardHints = listOf("GB/T 31318"),
            purpose = "当早餐主食还是零食干吃：主食优先原片/纯燕麦，零食麦片更要看糖。",
            health = "即食水果麦片常加糖和油脂；纯燕麦片配料更短，升糖相对更稳。",
            effect = "宣传「高纤 / 低糖 / 无添加糖」时，营养表与配料糖源要能撑住，否则是营销话术。",
            economy = "按千克价比；独立杯装方便但明显更贵。"
        ),

        // ── 调味 ──────────────────────────────────────────
        BuyGuide(
            id = "soy_sauce",
            title = "酱油",
            keywords = listOf("酱油", "生抽", "老抽", "味极鲜", "酿造酱油"),
            standardHints = listOf("GB 2717", "GB/T 18186"),
            purpose = "日常炒菜凉拌选生抽；上色卤炖用老抽。先定用途，再比氨基酸态氮等级。",
            health = "钠普遍不低，少倒比换「零添加」口号更有效；需控盐时看每 10ml 钠含量。",
            effect = "标「酿造 / 特级」时，配料应以粮食发酵为主；氨基酸态氮等级应与特级/一级宣称一致。",
            economy = "大瓶更划算；同等级下比氨基酸态氮和净含量，不必为网红瓶型溢价。"
        ),
        BuyGuide(
            id = "vinegar",
            title = "食醋",
            keywords = listOf("食醋", "陈醋", "香醋", "米醋", "白醋", "醋"),
            standardHints = listOf("GB 2719", "GB/T 18187", "GB/T 18623"),
            purpose = "凉拌、蘸食、去腥或清洁用途不同；烹饪优先酿造醋，白醋多偏清洁/去腥。",
            health = "酿造醋一般负担不大；配制醋看是否过度标「养生」概念。",
            effect = "宣传「酿造 / 年份 / 地理标志」时，标准号与总酸、原料应能对应，对不上则宣传弱。",
            economy = "按升价和总酸比；礼盒陈醋贵在包装与品牌故事。"
        ),
        BuyGuide(
            id = "salt",
            title = "食用盐",
            keywords = listOf("食用盐", "加碘盐", "海盐", "湖盐", "岩盐", "低钠盐"),
            standardHints = listOf("GB 2721", "GB/T 5461"),
            purpose = "日常烹调用盐；低钠盐适合有需要且医生未限制钾摄入的人，不是人人必需。",
            health = "控盐关键是总量；低钠盐用氯化钾部分替代，肾病等需遵医嘱。",
            effect = "宣传「天然无碘 / 更健康」时，要看是否符合当地碘营养需要；无碘不是默认更好。",
            economy = "普通加碘盐性价比最高；海盐岩盐多为风味与包装溢价。"
        ),
        BuyGuide(
            id = "cooking_wine",
            title = "料酒",
            keywords = listOf("料酒", "黄酒", "烹饪酒", "葱姜料酒"),
            standardHints = listOf("GB/T 13662", "SB/T 10416"),
            purpose = "去腥增香用；不是饮用酒。腌肉、炒菜一点即可。",
            health = "关注含盐量和是否加香精色素；配料越短越好。",
            effect = "宣传「去腥力强 / 零添加」时，配料与钠含量要合理；酒精度过低且香精靠前则效果多靠香精。",
            economy = "小瓶易用完变味，适量规格即可；不必买很贵的「年份料酒」。"
        ),
        BuyGuide(
            id = "sauce_condiment",
            title = "复合酱料",
            keywords = listOf("辣椒酱", "甜面酱", "豆瓣酱", "番茄酱", "果酱酱料", "拌饭酱", "香菇酱", "牛肉酱", "蚝油", "沙拉酱", "蛋黄酱", "花生酱", "芝麻酱", "火锅蘸料"),
            standardHints = listOf("GB 2718", "GB/T 20560", "GB 2717"),
            purpose = "蘸食、炒菜提味还是拌饭；先定用量频率，再看钠和糖。",
            health = "多数酱料钠或糖不低，当「酱」用而不是当菜；看每 10g/勺的钠糖。",
            effect = "宣传「0脂 / 低钠 / 鲜香无添加」时，营养与配料要能对上；香精和增味剂靠前则风味多靠添加。",
            economy = "按单位重量比；大瓶家里吃得完再买，避免开封后浪费。"
        ),
        BuyGuide(
            id = "pickled_veg",
            title = "酱腌菜",
            keywords = listOf("酸菜", "榨菜", "泡菜", "酱菜", "腌菜", "萝卜干", "梅干菜", "雪菜", "橄榄菜", "下饭菜"),
            standardHints = listOf("GB 2714"),
            purpose = "当配菜/调味开胃，不宜当主菜大量配饭；先想清楚一餐大概吃多少。",
            health = "钠通常很高，盐和糖是否靠前很关键；控盐人群严格限量。",
            effect = "若宣传「低盐 / 少添加 / 手工腌制」，营养成分与配料要能对上；对不上就是营销话术。",
            economy = "按净含量比价，坛装外观常带溢价；小包装方便控量。"
        ),

        // ── 饮料 ──────────────────────────────────────────
        BuyGuide(
            id = "beverage",
            title = "饮料",
            keywords = listOf("饮料", "果汁饮料", "百分百果汁", "汽水", "碳酸", "茶饮料", "冰红茶", "冰绿茶", "绿茶饮料", "红茶饮料", "奶茶", "植物蛋白饮料", "乳酸菌饮料", "功能饮料", "运动饮料", "果味饮料", "苏打水", "矿泉水", "纯净水"),
            standardHints = listOf("GB 7101", "GB/T 31121"),
            purpose = "解渴、补水、提神还是当零食甜饮，目的不同：只解渴优先水或淡茶；甜饮按零食计。",
            health = "重点看糖和钠；「果汁饮料」不等于果汁，配料水和糖往往靠前。",
            effect = "宣称「维C / 电解质 / 果蔬」时，含量或配料占比要能对上；含量过低就难兑现宣传效果。",
            economy = "按升价和含糖量比；会员装/大瓶通常更便宜，但别因便宜多喝甜饮。"
        ),
        BuyGuide(
            id = "coffee",
            title = "咖啡",
            keywords = listOf("咖啡", "咖啡液", "挂耳咖啡", "速溶咖啡", "咖啡豆", "胶囊咖啡", "即饮咖啡"),
            standardHints = listOf("GB/T 30767", "GB/T 29602"),
            purpose = "提神、佐餐还是当甜饮：黑咖啡偏提神，加糖奶的即饮更偏零食。",
            health = "关注是否加糖、植脂末和反式脂肪；敏感人群注意咖啡因总量。",
            effect = "宣传「0糖 / 冷萃 / 精品豆」时，配料与糖含量要能对应；植脂末却主打「丝滑奶香」则宣传偏弱。",
            economy = "按杯成本比；胶囊与即饮方便但更贵，家用豆/粉通常更划算。"
        ),

        // ── 休闲零食 ──────────────────────────────────────
        BuyGuide(
            id = "biscuit",
            title = "饼干糕点",
            keywords = listOf("饼干", "曲奇", "威化", "酥饼", "蛋糕", "糕点", "蛋卷", "派", "铜锣烧", "沙琪玛", "桃酥"),
            standardHints = listOf("GB 7099", "GB/T 20980"),
            purpose = "解馋零食还是正餐替代，标准不同：前者控频次，后者更要看糖油和饱腹感。",
            health = "关注糖、饱和脂肪、反式脂肪和钠；配料靠前若是糖/油/植脂末，更偏零食。",
            effect = "包装宣称「高纤 / 低糖 / 无添加蔗糖」时，营养数字与甜味来源要能支撑；对不上就是营销话术。",
            economy = "按千克或每袋份数比价；独立小包装方便但更贵。"
        ),
        BuyGuide(
            id = "bread",
            title = "包装面包",
            keywords = listOf("切片面包", "全麦面包", "吐司", "手撕面包", "包装面包", "面包片", "汉堡胚", "贝果"),
            standardHints = listOf("GB/T 20981"),
            purpose = "当早餐主食还是甜点小餐包：主食看全麦与配料长短，甜面包按零食计。",
            health = "关注糖、油脂和是否用大量改良剂；真全麦应能看到全麦粉靠前，不只是褐色外观。",
            effect = "宣传「全麦 / 低糖 / 无添加」时，配料与营养表要能对应；糖油靠前却主打「健康早餐」则宣传偏弱。",
            economy = "按千克或片数比价；短保现制通常更贵，长保吐司更耐放。"
        ),
        BuyGuide(
            id = "chocolate",
            title = "巧克力",
            keywords = listOf("巧克力", "黑巧", "可可脂", "代可可脂", "朱古力"),
            standardHints = listOf("GB/T 19343", "SB/T 10401"),
            purpose = "先想清楚：解馋零食、烘焙原料，还是送礼。用途不同，对可可含量和口感要求差很多。",
            health = "看可可液块/可可脂是否靠前、糖和反式脂肪是否偏高；代可可脂巧克力更偏零食属性。",
            effect = "包装若写「高可可」「纯脂」，配料与可可含量要能对应；代可可脂却主打「醇厚可可」时，宣传往往撑不住。",
            economy = "按净含量和可可含量比价，别只看品牌或礼盒包装溢价。"
        ),
        BuyGuide(
            id = "nuts",
            title = "坚果炒货",
            keywords = listOf("坚果", "每日坚果", "杏仁", "核桃", "腰果", "开心果", "瓜子", "花生", "碧根果", "夏威夷果", "炒货"),
            standardHints = listOf("GB/T 22165", "GB/T 29660"),
            purpose = "当加餐蛋白来源，还是追剧零食：前者选少盐少糖原味，后者要控量和调味。",
            health = "原味坚果脂肪偏高但属性自然；蜜焗、盐焗、糖衣款糖盐更高。",
            effect = "宣传「每日坚果 / 高蛋白 / 无添加」时，配料是否只有坚果与少量盐，要能对上宣称。",
            economy = "按千克出仁率比价；混合小包装方便但单价高。"
        ),
        BuyGuide(
            id = "chips",
            title = "薯片膨化",
            keywords = listOf("薯片", "薯条", "膨化", "锅巴", "虾条", "玉米片零食", "脆片"),
            standardHints = listOf("GB/T 22699"),
            purpose = "纯解馋零食，按「偶尔吃」买，别当主食替代。",
            health = "油炸或膨化后能量密度高，关注油、钠和调味料；吃的时候计入口感份量。",
            effect = "宣传「非油炸 / 低盐 / 烘烤」时，工艺与钠含量要能支撑，否则易是话术。",
            economy = "按净含量比；大袋更便宜，但开封后易受潮、也更容易多吃。"
        ),
        BuyGuide(
            id = "candy",
            title = "糖果果冻",
            keywords = listOf("糖果", "软糖", "硬糖", "巧克力糖", "果冻", "布丁", "奶糖", "口香糖", "薄荷糖"),
            standardHints = listOf("GB 17399", "GB 19299"),
            purpose = "应景零食或口气清新即可，不承担营养目标。",
            health = "主体是糖；关注是否高甜、着色剂多少，以及果冻对幼儿的呛噎风险提示。",
            effect = "宣传「无糖 / 维C软糖 / 果汁含量」时，甜味来源与含量要能对上；维C含量过低难称「补充」。",
            economy = "按重量或粒数比价；IP联名包装溢价高。"
        ),
        BuyGuide(
            id = "dried_fruit",
            title = "蜜饯果干",
            keywords = listOf("蜜饯", "果脯", "水果干", "果干", "葡萄干", "蔓越莓干", "芒果干", "杏干", "无花果干", "蔬果干", "话梅", "凉果"),
            standardHints = listOf("GB/T 10782", "GB 14884"),
            purpose = "解馋零食或偶尔加餐；当糖油零食看待，别当新鲜水果替代。",
            health = "关注加糖、硫熏和钠；配料只有水果本身的果干通常更简单，蜜饯/凉果往往更甜更加工。",
            effect = "宣传「阳光果干 / 无添加糖 / 只有水果」时，配料表应几乎只有水果或果汁，否则宣传难兑现。",
            economy = "按千克干果价比；独立小包装方便但单价高。"
        ),
        BuyGuide(
            id = "jerky",
            title = "肉脯肉松",
            keywords = listOf("肉脯", "肉干", "牛肉干", "猪肉脯", "肉松", "肉脯干", "手撕牛肉", "风干牛肉"),
            standardHints = listOf("GB/T 23493", "GB/T 23968"),
            purpose = "高蛋白零食或配粥小菜；当加工肉零食，不是每天大量主菜。",
            health = "关注钠、糖和是否大量淀粉填充；儿童肉松还要看是否过甜过碎。",
            effect = "宣传「纯肉 / 高蛋白 / 无淀粉」时，配料肉是否第一位、有无淀粉糖浆要能对上。",
            economy = "按千克蛋白质价比；很便宜的肉脯往往糖和淀粉更多。"
        ),

        // ── 速食方便 ──────────────────────────────────────
        BuyGuide(
            id = "instant_noodles",
            title = "方便面",
            keywords = listOf("方便面", "泡面", "拉面桶", "干脆面", "方便粉丝", "螺蛳粉", "酸辣粉", "米线袋装"),
            standardHints = listOf("GB/T 23586", "GB 17400"),
            purpose = "应急一餐或解馋，不是日常主食结构的主力。",
            health = "钠往往很高，油包/酱包是大头；可少放包料，搭配鸡蛋蔬菜更稳妥。",
            effect = "宣传「非油炸 / 低钠 / 大分量真材实料」时，工艺与钠、配料表要能对应。",
            economy = "按桶/包单价比；联名款和杯面通常更贵。"
        ),
        BuyGuide(
            id = "porridge_can",
            title = "八宝粥",
            keywords = listOf("八宝粥", "罐头粥", "速食粥", "即食粥", "莲子粥", "桂圆粥"),
            standardHints = listOf("GB/T 10786"),
            purpose = "应急早餐或加餐粥品；当方便主食可以，别天天替代一顿均衡正餐。",
            health = "关注糖和是否过甜；配料豆子谷物越多通常越好，糖浆靠前则偏甜食。",
            effect = "宣传「无糖 / 杂粮多 / 代餐」时，糖含量与杂粮排序要能支撑，否则难称代餐。",
            economy = "按罐净含量比价；多连包通常更便宜。"
        ),
        BuyGuide(
            id = "self_heating",
            title = "自热食品",
            keywords = listOf("自热火锅", "自热米饭", "自热煲仔", "自热宽粉", "自热食品"),
            standardHints = emptyList(),
            purpose = "外出或懒得开火的应急餐；家里有条件仍建议正餐更均衡。",
            health = "整体偏高钠高油，配菜多为加工菜；当「偶尔方便餐」，别天天吃。",
            effect = "宣传「大分量 / 真牛肉 / 低卡」时，肉含量与营养数字要能对上，虚标分量很常见。",
            economy = "单价通常明显高于自己煮；为便利付费可以，但要比清楚净菜量。"
        ),
        BuyGuide(
            id = "frozen_food",
            title = "速冻食品",
            keywords = listOf("速冻", "水饺", "汤圆", "馄饨", "包子速冻", "速冻披萨", "冷冻薯条", "冷冻鸡块", "手抓饼"),
            standardHints = listOf("GB 19295"),
            purpose = "备餐救急或省时主食；看是主菜饺子还是油炸小食，标准不同。",
            health = "关注钠、油炸方式和馅料肉含量；配菜沙拉一起吃更平衡。",
            effect = "宣传「鲜肉多 / 无添加 / 儿童配方」时，配料表肉排序与钠糖要能撑住宣称。",
            economy = "按千克或只数比价；会员装通常更划算，注意冰箱能装下。"
        ),

        // ── 肉蛋豆与罐头 ──────────────────────────────────
        BuyGuide(
            id = "egg",
            title = "蛋类",
            keywords = listOf("鸡蛋", "鲜蛋", "无菌蛋", "咸蛋", "皮蛋", "鹌鹑蛋", "蛋液"),
            standardHints = listOf("GB 2749"),
            purpose = "日常优质蛋白来源；先看新鲜与贮存，再看「可生食」等特殊用途是否真需要。",
            health = "普通鲜蛋营养足够；咸蛋皮蛋钠更高，当调味蛋控量。",
            effect = "宣传「可生食 / 富硒 / 土鸡」时，要有对应工艺或检测说明，否则宣传难核实。",
            economy = "按斤价比；品牌无菌蛋溢价买的是工艺与便利，按需求选。"
        ),
        BuyGuide(
            id = "sausage",
            title = "火腿肠",
            keywords = listOf("火腿肠", "香肠", "肉肠", "热狗肠", "午餐肉肠", "脆皮肠", "烤肠"),
            standardHints = listOf("GB/T 20712", "GB 2730"),
            purpose = "方便蛋白或配菜，不是每天大量当主菜的首选。",
            health = "加工肉，关注钠、淀粉填充和亚硝酸盐；当配菜少量更合适。",
            effect = "宣传「肉含量高 / 无淀粉」时，配料表肉是否第一位、是否有淀粉要能对上。",
            economy = "按千克肉价心里有数；很便宜的肠往往淀粉和水更多。"
        ),
        BuyGuide(
            id = "soy_products",
            title = "豆制品",
            keywords = listOf("豆腐", "豆腐干", "豆干", "豆皮", "豆奶", "豆浆", "腐竹", "素肉", "植物肉"),
            standardHints = listOf("GB/T 22106", "GB/T 22464"),
            purpose = "素食蛋白、炒菜原料还是零食豆干；零食卤味豆干更要看钠糖。",
            health = "原味豆腐/豆浆相对简单；调味豆干、素肉肠常更高钠和添加剂。",
            effect = "宣传「高蛋白植物肉 / 无添加」时，蛋白质与配料要能支撑；香精调味靠前则偏零食。",
            economy = "按蛋白质单价比；冷藏短保更鲜但单价常更高。"
        ),
        BuyGuide(
            id = "canned_food",
            title = "罐头",
            keywords = listOf("罐头", "午餐肉", "鱼罐头", "水果罐头", "番茄罐头", "玉米罐头", "豆类罐头"),
            standardHints = listOf("GB/T 14215", "GB 7098"),
            purpose = "应急库存、做饭备料还是直接当菜；水果罐头当甜点看糖水。",
            health = "咸罐头看钠，水果罐头看糖浆；可优先选清水/淡盐水包装。",
            effect = "宣传「0添加 / 鲜炖同款」时，配料与钠糖要能对上；汤汁很咸则健康宣称弱。",
            economy = "按固形物净重比价，别只看瓶重大；大罐做饭更划算。"
        ),

        // ── 干货冲调与其他 ────────────────────────────────
        BuyGuide(
            id = "dried_goods",
            title = "干货菌菇",
            keywords = listOf("木耳", "香菇干", "干香菇", "银耳", "黄花菜", "笋干", "紫菜", "海带干", "粉丝", "粉条", "腐竹干", "南北货", "干货"),
            standardHints = emptyList(),
            purpose = "家常备料做菜汤；先看复水后用途，再比产地故事。",
            health = "关注是否硫熏、杂质和贮存受潮；正规包装与保质期比「野生」口号更实际。",
            effect = "宣传「无硫 / 特级 / 野生」时，应有对应说明或等级信息，否则宣传难核实。",
            economy = "按干重和复水出成比价；礼盒装通常贵在包装。"
        ),
        BuyGuide(
            id = "instant_mix",
            title = "冲调粉",
            keywords = listOf("芝麻糊", "豆奶粉", "豆浆粉", "核桃粉", "杏仁粉", "藕粉", "米粉冲调", "可可粉冲调", "营养麦粉", "五谷粉", "阿华田", "高乐高"),
            standardHints = emptyList(),
            purpose = "快手早餐或加餐饮；当辅食/零食都可以，但别默认等于一杯奶或一顿均衡餐。",
            health = "很多冲调粉糖和油脂不低；配料糖/植脂末靠前时更偏甜饮。",
            effect = "宣传「高钙 / 无添加糖 / 代餐」时，营养表与糖源要能对上，代餐宣称尤其要谨慎核对。",
            economy = "按冲调杯成本比；独立条装方便但更贵。"
        ),
        BuyGuide(
            id = "tea",
            title = "茶叶",
            keywords = listOf("茶叶", "绿茶", "红茶", "乌龙茶", "普洱", "花茶", "袋泡茶", "茶包", "白茶", "黑茶"),
            standardHints = listOf("GB/T 14456", "GB/T 13738"),
            purpose = "日常清饮、待客还是礼品：自饮看口感与耐泡，礼品才看包装档次。",
            health = "清饮几乎无糖；调味茶/奶茶粉不在此类。敏感人群注意浓茶与空腹。",
            effect = "宣传「明前 / 核心产区 / 一级」时，等级与产地信息应能对应，否则易为噱头。",
            economy = "按克价比；过度包装礼盒溢价高，自饮可选散装或简装。"
        ),
        BuyGuide(
            id = "honey_jam",
            title = "蜂蜜果酱",
            keywords = listOf("蜂蜜", "果酱", "果蔬酱", "麦芽糖浆", "糖浆", "面包酱"),
            standardHints = listOf("GB 14963", "GB/T 22474"),
            purpose = "涂抹、调味或替代部分甜味；当糖看待，不是保健品。",
            health = "主体是糖；蜂蜜不对一岁以下婴儿；果酱看含果量和加糖量。",
            effect = "宣传「纯蜂蜜 / 高果肉 / 无添加糖」时，配料应单一或果肉靠前，否则名不副实。",
            economy = "按千克价比；进口小瓶常贵在包装与产地故事。"
        )
    )

    /**
     * 用产品名 + 执行标准匹配品类购买标准。
     * 标准号命中优先；否则按关键词长短优先（避免「奶」误伤过多时仍可用更长短语）。
     */
    fun match(productName: String, standardCode: String = ""): BuyGuide? {
        val name = productName.trim()
        val standards = FoodStandardLibrary.extractCodes(standardCode)
            .map { FoodStandardLibrary.normalize(it) }
            .toSet()

        val byStandard = all.firstOrNull { guide ->
            guide.standardHints.any { hint ->
                val key = FoodStandardLibrary.normalize(hint)
                standards.any { it == key }
            }
        }
        if (byStandard != null) return byStandard
        if (name.isBlank()) return null

        return all
            .mapNotNull { guide ->
                val hit = guide.keywords
                    .filter { kw -> name.contains(kw, ignoreCase = true) }
                    .maxByOrNull { it.length }
                hit?.let { guide to it.length }
            }
            .maxWithOrNull(compareBy({ it.second }, { -all.indexOf(it.first) }))
            ?.first
    }
}
