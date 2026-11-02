package com.nutrilens.engine

/** 添加剂提示等级：LOW=常规；NOTE=有需要了解的信息；CAUTION=需要结合个人情况特别留意。 */
enum class AdditiveRisk { LOW, NOTE, CAUTION }

/**
 * 常用食品添加剂条目。
 *
 * 重要说明：本库用于“看懂配料表”，不是毒性排行榜。
 * 食品添加剂的安全性要看「是否允许使用、使用范围、实际摄入量、个人情况」，
 * 不能抛开剂量谈毒性。所有 ADI / 限量信息以 GB 2760-2024 与 JECFA/EFSA 公开评估为准，
 * 具体产品的实际添加量应看标签或咨询生产企业。
 */
data class Additive(
    val id: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val ins: String = "",
    val category: String,
    val function: String,
    val commonFoods: List<String> = emptyList(),
    val adi: String = "未设数值 ADI（按 GB 2760 使用范围和最大使用量执行）",
    val useNote: String = "",
    val safetyNote: String = "",
    val sensitiveGroups: List<String> = emptyList(),
    val risk: AdditiveRisk = AdditiveRisk.LOW,
    val sources: List<String> = listOf(SOURCE_GB)
)

const val SOURCE_GB = "GB 2760-2024《食品安全国家标准 食品添加剂使用标准》"
const val SOURCE_JECFA = "JECFA（FAO/WHO 食品添加剂联合专家委员会）评估"
const val SOURCE_EFSA = "EFSA（欧洲食品安全局）评估"

private const val DEFAULT_ADI = "未设数值 ADI（按 GB 2760 使用范围和最大使用量执行）"

private fun a(
    id: String,
    name: String,
    category: String,
    function: String,
    aliases: List<String> = emptyList(),
    ins: String = "",
    commonFoods: List<String> = emptyList(),
    adi: String = DEFAULT_ADI,
    useNote: String = "",
    safetyNote: String = "",
    sensitiveGroups: List<String> = emptyList(),
    risk: AdditiveRisk = AdditiveRisk.LOW,
    sources: List<String> = listOf(SOURCE_GB)
): Additive = Additive(
    id = id, name = name, aliases = aliases, ins = ins, category = category, function = function,
    commonFoods = commonFoods, adi = adi, useNote = useNote, safetyNote = safetyNote,
    sensitiveGroups = sensitiveGroups, risk = risk, sources = sources
)

object AdditiveLibrary {

    val all: List<Additive> = listOf(
        // ---------------- 防腐剂 ----------------
        a(
            "sodium-benzoate", "苯甲酸钠", "防腐剂", "抑制细菌、酵母和霉菌生长",
            aliases = listOf("苯甲酸", "苯甲酸盐"), ins = "E211 / INS 211",
            commonFoods = listOf("碳酸饮料", "酱油", "酱菜", "果酱", "蜜饯"),
            adi = "0–5 mg/kg 体重/日（以苯甲酸计，JECFA）",
            useNote = "在酸性食品中抑菌效果较好，常与山梨酸钾复配。",
            safetyNote = "按 GB 2760 规定范围和限量使用通常安全；婴幼儿食品不允许使用。",
            sensitiveGroups = listOf("婴幼儿食品不得使用"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "potassium-sorbate", "山梨酸钾", "防腐剂", "抑制霉菌、酵母和部分细菌",
            aliases = listOf("山梨酸", "山梨酸盐"), ins = "E202 / INS 202",
            commonFoods = listOf("饮料", "果酱", "糕点", "乳制品", "酱菜"),
            adi = "0–25 mg/kg 体重/日（以山梨酸计，JECFA）",
            useNote = "对霉菌、酵母效果好，pH 越低效果越强。",
            safetyNote = "按标准使用通常安全；少数人可能出现皮肤刺激，食品中常规摄入风险很低。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-dehydroacetate", "脱氢乙酸钠", "防腐剂", "抑制霉菌和酵母",
            aliases = listOf("脱氢乙酸", "脱氢醋酸盐"), ins = "E266 / INS 266",
            commonFoods = listOf("面包", "糕点", "酱菜", "腐乳", "淀粉制品"),
            adi = "0–0.5 mg/kg 体重/日（JECFA）",
            useNote = "GB 2760-2024 对其使用范围和限量有明确规定，应以最新标准为准。",
            safetyNote = "按标准范围和限量使用通常安全；不要购买超范围、超限量使用的小作坊产品。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-nitrite", "亚硝酸钠", "防腐剂 / 护色剂", "肉制品发色，并抑制肉毒梭菌",
            aliases = listOf("亚硝酸盐", "亚硝酸钾"), ins = "E250 / INS 250",
            commonFoods = listOf("腊肉", "香肠", "火腿", "培根", "酱卤肉"),
            adi = "0–0.07 mg/kg 体重/日（以亚硝酸根计，JECFA）",
            useNote = "对肉毒梭菌的抑制是重要的食品安全作用；必须严格按 GB 2760 的残留量要求使用。",
            safetyNote = "在允许范围内使用是为了控制肉毒中毒风险；高温油炸、反复加热或与胺类物质共同存在时，理论上可能形成亚硝胺。日常饮食应控制腌制肉制品总量，搭配新鲜蔬果。",
            sensitiveGroups = listOf("婴幼儿食品禁用", "孕妇尽量少吃腌制肉制品"),
            risk = AdditiveRisk.CAUTION,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-nitrate", "硝酸钠", "防腐剂 / 护色剂", "在肉中缓慢转化为亚硝酸盐，用于长期腌制",
            aliases = listOf("硝酸盐", "硝酸钾"), ins = "E251 / E252",
            commonFoods = listOf("腊肉", "火腿", "长期腌制肉制品"),
            adi = "0–3.7 mg/kg 体重/日（以硝酸根计，JECFA）",
            useNote = "多用于需要较长腌制期的肉制品，最终以亚硝酸盐/硝酸盐残留量控制。",
            safetyNote = "与亚硝酸盐同属腌制肉制品相关添加剂；重点仍是控制腌制肉制品摄入量，而不是把合规添加剂当成毒物。",
            sensitiveGroups = listOf("婴幼儿食品禁用", "孕妇尽量少吃"),
            risk = AdditiveRisk.CAUTION,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sulfur-dioxide", "二氧化硫", "防腐剂 / 漂白剂 / 抗氧化剂", "抑制微生物、防止褐变、漂白",
            aliases = listOf("亚硫酸盐", "亚硫酸钠", "焦亚硫酸钠", "焦亚硫酸钾", "低亚硫酸钠"),
            ins = "E220–E228 / INS 220–228",
            commonFoods = listOf("葡萄酒", "果干", "蜜饯", "腐竹", "笋干", "果汁"),
            adi = "0–0.7 mg/kg 体重/日（以二氧化硫计，JECFA）",
            useNote = "葡萄酒、果干中常见；部分产品会标注“含亚硫酸盐”。",
            safetyNote = "对亚硫酸盐敏感人群（尤其是部分哮喘患者）可能诱发不适；普通人群按标准摄入通常风险低。",
            sensitiveGroups = listOf("哮喘/亚硫酸盐敏感者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-diacetate", "双乙酸钠", "防腐剂", "抑制霉菌和细菌",
            aliases = listOf("二乙酸钠"), ins = "E262 / INS 262",
            commonFoods = listOf("粮食制品", "酱菜", "糕点", "调味料"),
            adi = "0–15 mg/kg 体重/日（JECFA）",
            useNote = "常用于粮食制品防霉。",
            safetyNote = "按标准使用通常安全。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "calcium-propionate", "丙酸钙", "防腐剂", "抑制霉菌，常用于面包防霉",
            aliases = listOf("丙酸", "丙酸钠"), ins = "E282 / INS 282",
            commonFoods = listOf("面包", "糕点", "馒头", "豆制品"),
            adi = "未设限量 ADI（JECFA 认为按良好生产规范使用安全）",
            useNote = "面包、糕点中常见，主要防霉。",
            safetyNote = "按标准使用通常安全；丙酸也是人体短链脂肪酸代谢产物之一。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "nisin", "乳酸链球菌素", "防腐剂", "天然抗菌肽，抑制革兰阳性菌",
            aliases = listOf("乳酸链球菌素A", "Nisin"), ins = "E234 / INS 234",
            commonFoods = listOf("乳制品", "罐头", "肉制品", "植物蛋白饮料"),
            adi = "0–33,000 IU/kg 体重/日（JECFA）",
            useNote = "属于微生物来源的天然防腐剂，常与热处理配合。",
            safetyNote = "按标准使用通常安全；对 nisin 过敏者极少见。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "natamycin", "纳他霉素", "防腐剂", "抑制霉菌和酵母，多用于表面防腐",
            aliases = listOf("游霉素", "匹马菌素"), ins = "E235 / INS 235",
            commonFoods = listOf("奶酪表面", "肉制品表面", "糕点表面"),
            adi = "0–0.3 mg/kg 体重/日（JECFA）",
            useNote = "通常喷洒在食品表面，防霉。",
            safetyNote = "按标准使用通常安全；表面使用后残留量受标准控制。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "parabens", "对羟基苯甲酸酯类", "防腐剂", "抑制霉菌、酵母和细菌",
            aliases = listOf("对羟基苯甲酸乙酯", "对羟基苯甲酸丙酯", "尼泊金酯"), ins = "E214–E219 / INS 214–219",
            commonFoods = listOf("酱油", "饮料", "果酱", "糕点"),
            adi = "0–10 mg/kg 体重/日（以对羟基苯甲酸计，JECFA）",
            useNote = "GB 2760 对具体品种和使用范围有规定。",
            safetyNote = "按标准使用通常安全；少数人可能对酯类防腐剂敏感。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),

        // ---------------- 甜味剂 ----------------
        a(
            "aspartame", "阿斯巴甜", "甜味剂", "提供甜味，甜度约为蔗糖的 180–220 倍",
            aliases = listOf("天冬甜素", "阿斯巴坦", "Aspartame"), ins = "E951 / INS 951",
            commonFoods = listOf("无糖饮料", "口香糖", "低糖甜品", "乳饮料"),
            adi = "0–40 mg/kg 体重/日（JECFA/EFSA）",
            useNote = "常与安赛蜜、三氯蔗糖复配；苯丙酮尿症（PKU）患者需避开，标签应标注“含苯丙氨酸”。",
            safetyNote = "JECFA 与各国监管机构维持 0–40 mg/kg 体重/日的 ADI；IARC 2023 年将其列为 2B 类“可能致癌”，但 IARC 分类不等于按日常摄入量即致癌，JECFA 同时认为在 ADI 内摄入是安全的。PKU 患者必须避免。",
            sensitiveGroups = listOf("苯丙酮尿症（PKU）患者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA, SOURCE_EFSA, "IARC 2023 年分类；JECFA 2023 年风险评估")
        ),
        a(
            "acesulfame-k", "安赛蜜", "甜味剂", "提供甜味，甜度约为蔗糖的 200 倍",
            aliases = listOf("乙酰磺胺酸钾", "AK糖", "Acesulfame K"), ins = "E950 / INS 950",
            commonFoods = listOf("饮料", "乳饮料", "糖果", "烘焙食品"),
            adi = "0–15 mg/kg 体重/日（JECFA）",
            useNote = "常与阿斯巴甜或三氯蔗糖复配，改善甜味曲线。",
            safetyNote = "按 ADI 范围使用通常安全；极少数人报告口苦后味。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sucralose", "三氯蔗糖", "甜味剂", "提供甜味，甜度约为蔗糖的 600 倍",
            aliases = listOf("蔗糖素", "Sucralose"), ins = "E955 / INS 955",
            commonFoods = listOf("饮料", "烘焙食品", "乳制品", "口香糖"),
            adi = "0–15 mg/kg 体重/日（JECFA）",
            useNote = "耐热性较好，常用于无糖饮料和烘焙。",
            safetyNote = "按 ADI 范围使用通常安全；高温长时间加热可能产生少量降解产物，正常食品加工条件下风险低。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "cyclamate", "甜蜜素", "甜味剂", "提供甜味，甜度约为蔗糖的 30–50 倍",
            aliases = listOf("环己基氨基磺酸钠", "环磺酸盐", "Cyclamate"), ins = "E952 / INS 952",
            commonFoods = listOf("饮料", "蜜饯", "果冻", "酱菜"),
            adi = "0–11 mg/kg 体重/日（JECFA）",
            useNote = "部分国家不允许使用或限制使用；中国按 GB 2760 规定使用。",
            safetyNote = "按中国标准范围使用通常安全；对甜蜜素敏感者少见。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "saccharin", "糖精钠", "甜味剂", "提供甜味，甜度约为蔗糖的 300 倍",
            aliases = listOf("糖精", "Saccharin"), ins = "E954 / INS 954",
            commonFoods = listOf("饮料", "蜜饯", "酱菜", "糕点"),
            adi = "0–5 mg/kg 体重/日（JECFA）",
            useNote = "历史最悠久的合成甜味剂之一；婴幼儿食品不建议使用。",
            safetyNote = "早期动物实验的膀胱肿瘤问题未能在人体研究中得到一致证实，JECFA 维持 ADI；按标准使用通常安全。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "steviol-glycosides", "甜菊糖苷", "甜味剂", "天然来源高倍甜味剂",
            aliases = listOf("甜菊糖", "莱鲍迪苷A", "Steviol glycosides"), ins = "E960 / INS 960",
            commonFoods = listOf("饮料", "乳制品", "烘焙食品", "糖果"),
            adi = "0–4 mg/kg 体重/日（以甜菊醇当量计，JECFA）",
            useNote = "从甜叶菊中提取，常与赤藓糖醇复配。",
            safetyNote = "按 ADI 范围使用通常安全；极少数人报告轻微胃肠不适。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "erythritol", "赤藓糖醇", "甜味剂", "低热量糖醇，提供约蔗糖 70% 的甜度",
            aliases = listOf("赤藓醇", "Erythritol"), ins = "E968 / INS 968",
            commonFoods = listOf("无糖饮料", "糖果", "烘焙食品", "乳制品"),
            adi = "未设数值 ADI（JECFA 认为按良好生产规范使用安全）",
            useNote = "几乎不被人体代谢，热量很低。",
            safetyNote = "大量摄入（尤其空腹一次摄入较多）可能引起腹胀、腹泻；一般食品用量下耐受良好。",
            sensitiveGroups = listOf("肠易激综合征/对糖醇敏感者"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "xylitol", "木糖醇", "甜味剂", "糖醇，甜度接近蔗糖",
            aliases = listOf("Xylitol"), ins = "E967 / INS 967",
            commonFoods = listOf("无糖口香糖", "糖果", "糕点"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "口香糖中常见，不易被口腔细菌发酵。",
            safetyNote = "过量摄入可能腹泻；木糖醇对狗有严重毒性，家中养狗需收好。",
            sensitiveGroups = listOf("肠易激综合征者", "宠物狗家庭"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sorbitol", "山梨糖醇", "甜味剂 / 保湿剂", "糖醇，提供甜味并保持水分",
            aliases = listOf("山梨醇", "Sorbitol"), ins = "E420 / INS 420",
            commonFoods = listOf("无糖糖果", "糕点", "饮料", "蜜饯"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "也用作保湿剂，防止食品干裂。",
            safetyNote = "大量摄入可能引起腹胀、腹泻；对糖醇敏感者应控制一次摄入量。",
            sensitiveGroups = listOf("肠易激综合征者"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "maltitol", "麦芽糖醇", "甜味剂", "糖醇，甜度接近蔗糖",
            aliases = listOf("氢化麦芽糖", "Maltitol"), ins = "E965 / INS 965",
            commonFoods = listOf("无糖糖果", "无糖巧克力", "烘焙食品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "常用于无糖糖果和巧克力。",
            safetyNote = "过量摄入可能腹泻；血糖影响小于蔗糖，但糖尿病患者仍需计入总碳水。",
            sensitiveGroups = listOf("肠易激综合征者", "糖尿病患者需计入碳水"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "mogroside", "罗汉果甜苷", "甜味剂", "天然来源高倍甜味剂",
            aliases = listOf("罗汉果提取物", "Mogroside"), ins = "INS 970",
            commonFoods = listOf("饮料", "甜品", "乳制品"),
            adi = "未设数值 ADI（按 GB 2760 规定使用）",
            useNote = "从罗汉果中提取，甜度高、热量低。",
            safetyNote = "按标准使用通常安全；对罗汉果过敏者避免。",
            sources = listOf(SOURCE_GB)
        ),
        a(
            "polydextrose", "聚葡萄糖", "甜味剂 / 膳食纤维", "低热量填充型甜味剂和膳食纤维",
            aliases = listOf("Polydextrose"), ins = "E1200 / INS 1200",
            commonFoods = listOf("低糖食品", "饮料", "烘焙食品", "乳制品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "常用来替代部分糖和脂肪，增加膳食纤维。",
            safetyNote = "大量摄入可能腹胀、腹泻； gradual increase 可提高耐受。",
            sensitiveGroups = listOf("肠易激综合征者"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),

        // ---------------- 着色剂 ----------------
        a(
            "tartrazine", "柠檬黄", "着色剂", "赋予黄色",
            aliases = listOf("酒石黄", "Tartrazine"), ins = "E102 / INS 102",
            commonFoods = listOf("饮料", "糖果", "膨化食品", "腌渍菜", "冰淇淋"),
            adi = "0–7.5 mg/kg 体重/日（JECFA/EFSA）",
            useNote = "合成偶氮色素，颜色稳定、成本低。",
            safetyNote = "欧盟要求含柠檬黄等六种色素的食品标注“可能对儿童活动和注意力产生不良影响”；这只是一种可能性提示，不等于所有儿童都会受影响。",
            sensitiveGroups = listOf("儿童（欧盟标注提示）", "对偶氮色素敏感者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA, SOURCE_EFSA)
        ),
        a(
            "sunset-yellow", "日落黄", "着色剂", "赋予橙黄色",
            aliases = listOf("晚霞黄", "Sunset Yellow"), ins = "E110 / INS 110",
            commonFoods = listOf("饮料", "糖果", "果冻", "膨化食品"),
            adi = "GB 2760 按食品类别规定最大使用量；JECFA/EFSA 有评估",
            useNote = "合成偶氮色素，常用于橙色饮料和糖果。",
            safetyNote = "与柠檬黄类似，欧盟对含该色素的食品有儿童注意力提示；按标准使用通常风险低。",
            sensitiveGroups = listOf("儿童（欧盟标注提示）", "对偶氮色素敏感者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA, SOURCE_EFSA)
        ),
        a(
            "ponceau-4r", "胭脂红", "着色剂", "赋予红色",
            aliases = listOf("丽春红4R", "Ponceau 4R"), ins = "E124 / INS 124",
            commonFoods = listOf("饮料", "糖果", "蜜饯", "肉制品"),
            adi = "GB 2760 按食品类别规定最大使用量；JECFA/EFSA 有评估",
            useNote = "合成偶氮色素，红色鲜艳。",
            safetyNote = "欧盟对含该色素的食品有儿童注意力提示；按标准使用通常风险低。",
            sensitiveGroups = listOf("儿童（欧盟标注提示）", "对偶氮色素敏感者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA, SOURCE_EFSA)
        ),
        a(
            "allura-red", "诱惑红", "着色剂", "赋予红色",
            aliases = listOf("Allura Red", "FD&C Red No.40"), ins = "E129 / INS 129",
            commonFoods = listOf("饮料", "糖果", "果冻", "烘焙食品"),
            adi = "GB 2760 按食品类别规定最大使用量；JECFA/EFSA 有评估",
            useNote = "合成偶氮色素，常见于红色饮料和糖果。",
            safetyNote = "欧盟对含该色素的食品有儿童注意力提示；按标准使用通常风险低。",
            sensitiveGroups = listOf("儿童（欧盟标注提示）", "对偶氮色素敏感者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA, SOURCE_EFSA)
        ),
        a(
            "brilliant-blue", "亮蓝", "着色剂", "赋予蓝色",
            aliases = listOf("Brilliant Blue", "FD&C Blue No.1"), ins = "E133 / INS 133",
            commonFoods = listOf("饮料", "糖果", "果冻", "冰淇淋"),
            adi = "GB 2760 按食品类别规定最大使用量；JECFA/EFSA 有评估",
            useNote = "常与柠檬黄复配调出绿色。",
            safetyNote = "按标准使用通常安全；极少数人可能过敏。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "caramel-color", "焦糖色", "着色剂", "赋予棕褐色",
            aliases = listOf("焦糖色素", "Caramel colour"), ins = "E150a–E150d / INS 150",
            commonFoods = listOf("酱油", "饮料", "糖果", "烘焙食品"),
            adi = "JECFA 按焦糖色类别分别评估；GB 2760 按食品类别规定最大使用量",
            useNote = "分为普通法、苛性硫酸盐法、氨法、亚硫酸铵法等类别，用途不同。",
            safetyNote = "按标准使用通常安全；不同工艺类别的副产物控制不同，购买正规产品即可。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "titanium-dioxide", "二氧化钛", "着色剂", "赋予白色和不透明感",
            aliases = listOf("钛白粉", "Titanium dioxide"), ins = "E171 / INS 171",
            commonFoods = listOf("糖果", "口香糖", "白色涂层", "烘焙装饰"),
            adi = "EFSA 2021 年认为无法确立安全摄入量；欧盟自 2022 年起不再允许作为食品添加剂；中国按 GB 2760 规定使用",
            useNote = "中国 GB 2760 允许其在规定食品类别中按限量使用；欧盟已禁止作为食品添加剂。",
            safetyNote = "这是一个法规差异较大的添加剂：欧盟基于 2021 年 EFSA 评估不再允许作为食品添加剂，中国仍按 GB 2760 管理。看到它不必恐慌，但可关注产品是否符合中国法规与自身选择。",
            sensitiveGroups = listOf("关注欧盟法规差异者"),
            risk = AdditiveRisk.CAUTION,
            sources = listOf(SOURCE_GB, SOURCE_EFSA, "欧盟委员会 2022 年不再允许 E171 作为食品添加剂")
        ),
        a(
            "beta-carotene", "β-胡萝卜素", "着色剂 / 营养强化剂", "赋予橙黄色，也是维生素 A 前体",
            aliases = listOf("β胡萝卜素", "Beta-carotene"), ins = "E160a / INS 160a",
            commonFoods = listOf("饮料", "糖果", "食用油", "乳制品"),
            adi = "0–5 mg/kg 体重/日（以 β-胡萝卜素计，JECFA）",
            useNote = "天然来源或合成来源均有使用。",
            safetyNote = "食品着色用量通常很低；吸烟者长期大剂量补充 β-胡萝卜素补充剂可能增加肺癌风险，但食品着色剂量不可与高剂量补充剂混为一谈。",
            sensitiveGroups = listOf("吸烟者避免高剂量补充剂"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "monascus-red", "红曲红", "着色剂", "天然红曲来源的红色素",
            aliases = listOf("红曲色素", "Monascus red"), ins = "INS 160",
            commonFoods = listOf("肉制品", "腐乳", "糖果", "黄酒"),
            adi = "未设数值 ADI（按 GB 2760 规定使用）",
            useNote = "由红曲霉发酵产生，常用于传统肉制品和腐乳。",
            safetyNote = "按标准使用通常安全；红曲发酵产物中可能含少量桔霉素，正规企业会控制。",
            sources = listOf(SOURCE_GB)
        ),
        a(
            "lycopene", "番茄红素", "着色剂", "赋予红色，天然存在于番茄",
            aliases = listOf("Lycopene"), ins = "E160d / INS 160d",
            commonFoods = listOf("饮料", "糖果", "番茄制品", "保健食品"),
            adi = "未设数值 ADI（按 GB 2760 规定使用）",
            useNote = "天然类胡萝卜素色素。",
            safetyNote = "按标准使用通常安全；高剂量补充剂与食品着色不同。",
            sources = listOf(SOURCE_GB)
        ),
        a(
            "lutein", "叶黄素", "着色剂 / 营养强化剂", "赋予黄色，属于类胡萝卜素",
            aliases = listOf("Lutein"), ins = "E161b / INS 161b",
            commonFoods = listOf("饮料", "糖果", "保健食品"),
            adi = "0–2 mg/kg 体重/日（JECFA，叶黄素/玉米黄质合计）",
            useNote = "食品中作着色剂，保健食品中作营养强化。",
            safetyNote = "食品着色用量通常很低；高剂量补充剂应在专业指导下使用。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "curcumin", "姜黄素", "着色剂", "赋予黄色，来自姜黄",
            aliases = listOf("姜黄提取物", "Curcumin"), ins = "E100 / INS 100",
            commonFoods = listOf("咖喱", "饮料", "糖果", "调味料"),
            adi = "0–3 mg/kg 体重/日（JECFA）",
            useNote = "天然黄色色素，也用于咖喱调味。",
            safetyNote = "按标准使用通常安全；高剂量补充剂可能影响药物代谢，需谨慎。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),

        // ---------------- 增稠剂 / 乳化剂 ----------------
        a(
            "carrageenan", "卡拉胶", "增稠剂 / 稳定剂", "从红藻中提取，增加黏度和稳定性",
            aliases = listOf("角叉菜胶", "Carrageenan"), ins = "E407 / INS 407",
            commonFoods = listOf("乳饮料", "果冻", "冰淇淋", "肉制品"),
            adi = "JECFA 未设数值 ADI；EFSA 建议进一步评估",
            useNote = "在乳饮料中防止分层，在果冻中形成凝胶。",
            safetyNote = "按标准使用通常安全；部分体外和动物研究提示降解型卡拉胶可能刺激肠道，但食品级卡拉胶与降解型不同。肠易激综合征人群可留意自身反应。",
            sensitiveGroups = listOf("肠易激综合征者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA, SOURCE_EFSA)
        ),
        a(
            "xanthan-gum", "黄原胶", "增稠剂 / 稳定剂", "微生物发酵多糖，增加黏度",
            aliases = listOf("黄胶", "Xanthan gum"), ins = "E415 / INS 415",
            commonFoods = listOf("饮料", "酱料", "烘焙食品", "乳制品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "耐酸耐盐，常用于沙拉酱和饮料。",
            safetyNote = "按标准使用通常安全；大量摄入可能有轻泻作用。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "guar-gum", "瓜尔胶", "增稠剂 / 稳定剂", "从瓜尔豆中提取的多糖",
            aliases = listOf("瓜尔豆胶", "Guar gum"), ins = "E412 / INS 412",
            commonFoods = listOf("冰淇淋", "饮料", "酱料", "烘焙食品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "增稠、保水，改善口感。",
            safetyNote = "按标准使用通常安全；大量摄入可能腹胀。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "pectin", "果胶", "增稠剂 / 胶凝剂", "从水果中提取的多糖",
            aliases = listOf("Pectin"), ins = "E440 / INS 440",
            commonFoods = listOf("果酱", "果冻", "饮料", "酸奶"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "在果酱中形成凝胶。",
            safetyNote = "按标准使用通常安全；属于可溶性膳食纤维。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "cmc", "羧甲基纤维素钠", "增稠剂 / 稳定剂", "纤维素衍生物，增稠和稳定",
            aliases = listOf("羧甲基纤维素", "CMC", "CMC-Na"), ins = "E466 / INS 466",
            commonFoods = listOf("饮料", "冰淇淋", "烘焙食品", "乳制品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "防止饮料分层、冰淇淋冰晶。",
            safetyNote = "按标准使用通常安全；大量摄入可能有轻泻作用。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "microcrystalline-cellulose", "微晶纤维素", "增稠剂 / 抗结剂", "纤维素衍生物，增加稳定性和口感",
            aliases = listOf("MCC", "Microcrystalline cellulose"), ins = "E460 / INS 460",
            commonFoods = listOf("乳制品", "饮料", "烘焙食品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "常与卡拉胶等复配。",
            safetyNote = "按标准使用通常安全；属于不可溶性膳食纤维。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "mono-diglycerides", "单双甘油脂肪酸酯", "乳化剂", "改善油水混合和口感",
            aliases = listOf("单甘酯", "甘油脂肪酸酯", "Mono- and diglycerides"), ins = "E471 / INS 471",
            commonFoods = listOf("面包", "冰淇淋", "饮料", "乳制品"),
            adi = "未设限量 ADI（JECFA 认为按良好生产规范使用安全）",
            useNote = "最常见乳化剂之一，面包中延缓老化。",
            safetyNote = "按标准使用通常安全；属于脂肪类物质。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sucrose-esters", "蔗糖脂肪酸酯", "乳化剂", "改善油水混合",
            aliases = listOf("蔗糖酯", "Sucrose esters"), ins = "E473 / INS 473",
            commonFoods = listOf("饮料", "烘焙食品", "糖果", "乳制品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "常用于饮料稳定和烘焙。",
            safetyNote = "按标准使用通常安全。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "polysorbate-80", "聚山梨醇酯80", "乳化剂 / 稳定剂", "改善油水混合和稳定性",
            aliases = listOf("吐温80", "Polysorbate 80"), ins = "E433 / INS 433",
            commonFoods = listOf("饮料", "冰淇淋", "酱料", "乳制品"),
            adi = "0–25 mg/kg 体重/日（JECFA）",
            useNote = "常见于冰淇淋和饮料乳化物。",
            safetyNote = "按 ADI 范围使用通常安全；极少数人可能胃肠不适。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-alginate", "海藻酸钠", "增稠剂 / 稳定剂", "从褐藻中提取的多糖",
            aliases = listOf("褐藻酸钠", "Sodium alginate"), ins = "E401 / INS 401",
            commonFoods = listOf("饮料", "果冻", "冰淇淋", "乳制品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "增稠、成膜，也用于仿生食品。",
            safetyNote = "按标准使用通常安全；属于膳食纤维。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "agar", "琼脂", "增稠剂 / 胶凝剂", "从海藻中提取的胶凝多糖",
            aliases = listOf("琼胶", "Agar"), ins = "E406 / INS 406",
            commonFoods = listOf("果冻", "糖果", "乳制品", "甜品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "形成坚实凝胶，常用于果冻和软糖。",
            safetyNote = "按标准使用通常安全；属于膳食纤维。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "gellan-gum", "结冷胶", "增稠剂 / 稳定剂", "微生物发酵多糖",
            aliases = listOf("Gellan gum"), ins = "E418 / INS 418",
            commonFoods = listOf("饮料", "乳制品", "果冻", "植物基饮品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "低用量即可悬浮颗粒，常用于饮料。",
            safetyNote = "按标准使用通常安全。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),

        // ---------------- 酸度调节剂 / 膨松剂 ----------------
        a(
            "citric-acid", "柠檬酸", "酸度调节剂", "调节酸度、增强风味",
            aliases = listOf("枸橼酸", "Citric acid"), ins = "E330 / INS 330",
            commonFoods = listOf("饮料", "糖果", "果酱", "罐头"),
            adi = "未设限量 ADI（JECFA 认为按良好生产规范使用安全）",
            useNote = "最常见的酸味剂之一，也用作抗氧化协同剂。",
            safetyNote = "按标准使用通常安全；极大量摄入可能刺激牙齿和胃。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "malic-acid", "苹果酸", "酸度调节剂", "调节酸度、增强果味",
            aliases = listOf("DL-苹果酸", "Malic acid"), ins = "E296 / INS 296",
            commonFoods = listOf("饮料", "糖果", "果酱"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "酸味比柠檬酸更持久，常用于果味饮料。",
            safetyNote = "按标准使用通常安全。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "lactic-acid", "乳酸", "酸度调节剂", "调节酸度、防腐协同",
            aliases = listOf("Lactic acid"), ins = "E270 / INS 270",
            commonFoods = listOf("饮料", "乳制品", "肉制品", "酱菜"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "也用于调节肉制品 pH。",
            safetyNote = "按标准使用通常安全；乳酸是人体正常代谢产物。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "phosphoric-acid", "磷酸", "酸度调节剂", "提供酸味，常用于可乐型饮料",
            aliases = listOf("磷酸盐", "Phosphoric acid"), ins = "E338 / INS 338",
            commonFoods = listOf("可乐型饮料", "肉制品", "乳制品", "调味料"),
            adi = "JECFA 磷酸盐组 ADI 0–70 mg/kg 体重/日（以磷计）",
            useNote = "可乐型饮料中的特征酸味来源；磷酸盐也用于保水。",
            safetyNote = "一般人群按标准摄入通常安全；慢性肾病患者需控制总磷摄入，应遵医嘱。含磷可乐不宜大量替代饮水。",
            sensitiveGroups = listOf("慢性肾病患者"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-bicarbonate", "碳酸氢钠", "膨松剂 / 酸度调节剂", "受热产生二氧化碳，使食品膨松",
            aliases = listOf("小苏打", "Sodium bicarbonate"), ins = "E500 / INS 500",
            commonFoods = listOf("饼干", "糕点", "馒头", "饮料"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "最常用膨松剂之一。",
            safetyNote = "按标准使用通常安全；钠含量需计入总钠摄入。",
            sensitiveGroups = listOf("需限钠者注意总钠"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "aluminum-potassium-sulfate", "硫酸铝钾", "膨松剂", "明矾，传统膨松和稳定剂",
            aliases = listOf("明矾", "钾明矾", "硫酸铝铵", "铵明矾"), ins = "E522 / INS 522",
            commonFoods = listOf("油条", "粉丝", "粉条", "膨化食品"),
            adi = "JECFA 暂定每周耐受摄入量 2 mg/kg 体重/周（以铝计）",
            useNote = "GB 2760 对含铝添加剂的使用范围和限量有严格规定；部分食品已禁止使用。",
            safetyNote = "铝不是人体必需元素，长期过量摄入需关注；正规产品应符合 GB 2760 的铝残留限量。油条等不宜天天大量吃。",
            sensitiveGroups = listOf("儿童、孕妇注意总铝摄入"),
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "glucono-delta-lactone", "葡萄糖酸-δ-内酯", "酸度调节剂 / 膨松剂", "缓慢水解产生葡萄糖酸",
            aliases = listOf("葡萄糖酸内酯", "GDL"), ins = "E575 / INS 575",
            commonFoods = listOf("豆腐", "乳制品", "烘焙食品"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "内酯豆腐的凝固剂。",
            safetyNote = "按标准使用通常安全；葡萄糖酸是人体代谢产物。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),

        // ---------------- 增味剂 ----------------
        a(
            "msg", "谷氨酸钠", "增味剂", "提供鲜味",
            aliases = listOf("味精", "谷氨酸一钠", "MSG"), ins = "E621 / INS 621",
            commonFoods = listOf("酱油", "调味料", "方便食品", "餐馆菜肴"),
            adi = "未设数值 ADI（JECFA 认为按良好生产规范使用安全）",
            useNote = "谷氨酸是天然存在于番茄、海带、奶酪等食物中的氨基酸。",
            safetyNote = "所谓“中餐综合征”缺乏一致的科学证据；极少数敏感个体大量摄入后可能短暂不适。婴幼儿食品不宜额外添加。",
            sensitiveGroups = listOf("极少数敏感个体"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "nucleotides", "呈味核苷酸二钠", "增味剂", "与谷氨酸钠协同增强鲜味",
            aliases = listOf("5'-呈味核苷酸二钠", "肌苷酸二钠", "鸟苷酸二钠", "I+G"), ins = "E631 / E627 / INS 631/627",
            commonFoods = listOf("调味料", "方便面", "酱油", "汤料"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "常与味精复配，少量即可显著增鲜。",
            safetyNote = "按标准使用通常安全；痛风患者需关注总嘌呤摄入，但作为增味剂的用量通常很低。",
            sensitiveGroups = listOf("痛风/高尿酸者关注总嘌呤"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "disodium-succinate", "琥珀酸二钠", "增味剂", "提供贝类鲜味",
            aliases = listOf("丁二酸钠", "Disodium succinate"), ins = "E364 / INS 364",
            commonFoods = listOf("调味料", "饮料", "方便食品"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "常用于海鲜味调味。",
            safetyNote = "按标准使用通常安全；琥珀酸天然存在于贝类。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "food-flavoring", "食用香精", "食品用香料", "赋予或补充香气",
            aliases = listOf("食用香料", "食品用香精", "香精"), ins = "—",
            commonFoods = listOf("饮料", "糖果", "烘焙食品", "乳制品", "肉制品"),
            adi = "按 GB 2760 允许使用的食品用香料名单管理",
            useNote = "香精是混合物，标签通常只写“食用香精”，无法从名称判断具体成分。",
            safetyNote = "允许使用的香料经过安全评估，但“香精”种类极多，无法逐一判断；对特定香味成分过敏者应留意。",
            sources = listOf(SOURCE_GB)
        ),

        // ---------------- 抗氧化剂 ----------------
        a(
            "ascorbic-acid", "抗坏血酸", "抗氧化剂 / 营养强化剂", "抗氧化、防止褐变，也是维生素 C",
            aliases = listOf("维生素C", "维C", "Ascorbic acid"), ins = "E300 / INS 300",
            commonFoods = listOf("饮料", "肉制品", "果蔬罐头", "烘焙食品"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "在肉制品中帮助护色，在果汁中防止氧化。",
            safetyNote = "按标准使用通常安全；极高剂量补充剂可能引起胃肠不适。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-ascorbate", "抗坏血酸钠", "抗氧化剂 / 营养强化剂", "维生素 C 的钠盐，抗氧化",
            aliases = listOf("维生素C钠", "Sodium ascorbate"), ins = "E301 / INS 301",
            commonFoods = listOf("饮料", "肉制品", "果蔬制品"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "水溶性好，常用于饮料和肉制品。",
            safetyNote = "按标准使用通常安全。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "sodium-erythorbate", "异抗坏血酸钠", "抗氧化剂 / 护色剂", "抗氧化，帮助肉制品护色",
            aliases = listOf("异VC钠", "Sodium erythorbate"), ins = "E316 / INS 316",
            commonFoods = listOf("肉制品", "果蔬制品", "饮料"),
            adi = "0–5 mg/kg 体重/日（JECFA）",
            useNote = "常与亚硝酸盐配合使用，减少亚硝胺形成。",
            safetyNote = "按标准使用通常安全；本身不是维生素 C。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "tocopherol", "维生素E", "抗氧化剂 / 营养强化剂", "抗氧化，保护油脂",
            aliases = listOf("生育酚", "混合生育酚", "Vitamin E"), ins = "E307 / INS 307",
            commonFoods = listOf("食用油", "坚果", "烘焙食品", "保健食品"),
            adi = "0–2 mg/kg 体重/日（JECFA，以 α-生育酚当量计）",
            useNote = "天然抗氧化剂，常用于食用油。",
            safetyNote = "按标准使用通常安全；高剂量补充剂可能增加出血风险，尤其与抗凝药同用。",
            sensitiveGroups = listOf("服用抗凝药者注意高剂量补充剂"),
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "bha", "丁基羟基茴香醚", "抗氧化剂", "防止油脂氧化酸败",
            aliases = listOf("BHA", "Butylated hydroxyanisole"), ins = "E320 / INS 320",
            commonFoods = listOf("食用油", "油炸食品", "饼干", "方便食品"),
            adi = "0–0.5 mg/kg 体重/日（JECFA）",
            useNote = "常用于含油脂食品。",
            safetyNote = "按 ADI 范围使用通常安全；高剂量动物实验有争议，监管机构仍维持 ADI。",
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "bht", "二丁基羟基甲苯", "抗氧化剂", "防止油脂氧化酸败",
            aliases = listOf("BHT", "Butylated hydroxytoluene"), ins = "E321 / INS 321",
            commonFoods = listOf("食用油", "饼干", "方便食品", "坚果"),
            adi = "0–0.3 mg/kg 体重/日（JECFA）",
            useNote = "常与 BHA 复配。",
            safetyNote = "按 ADI 范围使用通常安全；高剂量动物实验有争议，监管机构仍维持 ADI。",
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "tbhq", "特丁基对苯二酚", "抗氧化剂", "防止油脂氧化酸败",
            aliases = listOf("TBHQ", "Tertiary butylhydroquinone"), ins = "E319 / INS 319",
            commonFoods = listOf("食用油", "方便面", "油炸食品"),
            adi = "0–0.7 mg/kg 体重/日（JECFA）",
            useNote = "耐高温，常用于煎炸油和方便面。",
            safetyNote = "按 ADI 范围使用通常安全；高剂量动物实验有争议，监管机构维持 ADI。",
            risk = AdditiveRisk.NOTE,
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "propyl-gallate", "没食子酸丙酯", "抗氧化剂", "防止油脂氧化",
            aliases = listOf("PG", "Propyl gallate"), ins = "E310 / INS 310",
            commonFoods = listOf("食用油", "油炸食品", "饼干"),
            adi = "0–1.4 mg/kg 体重/日（JECFA）",
            useNote = "常与 BHA/BHT 复配。",
            safetyNote = "按 ADI 范围使用通常安全；少数人可能过敏。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "tea-polyphenols", "茶多酚", "抗氧化剂", "天然多酚类抗氧化剂",
            aliases = listOf("茶提取物", "Tea polyphenols"), ins = "—",
            commonFoods = listOf("食用油", "肉制品", "饮料", "烘焙食品"),
            adi = "未设数值 ADI（按 GB 2760 规定使用）",
            useNote = "从茶叶中提取，天然抗氧化。",
            safetyNote = "按标准使用通常安全；高剂量补充剂可能影响铁吸收。",
            sources = listOf(SOURCE_GB)
        ),
        a(
            "rosemary-extract", "迷迭香提取物", "抗氧化剂", "天然抗氧化剂",
            aliases = listOf("迷迭香酸", "Rosemary extract"), ins = "E392 / INS 392",
            commonFoods = listOf("食用油", "肉制品", "烘焙食品"),
            adi = "未设数值 ADI（按 GB 2760 规定使用）",
            useNote = "天然抗氧化剂，常用于油脂和肉制品。",
            safetyNote = "按标准使用通常安全；对迷迭香/唇形科植物过敏者留意。",
            sources = listOf(SOURCE_GB)
        ),

        // ---------------- 抗结剂 / 其他 ----------------
        a(
            "silicon-dioxide", "二氧化硅", "抗结剂", "防止粉末结块",
            aliases = listOf("微粉硅胶", "Silicon dioxide"), ins = "E551 / INS 551",
            commonFoods = listOf("粉末食品", "调味料", "固体饮料", "食盐"),
            adi = "未设数值 ADI（JECFA）",
            useNote = "让粉末保持流动，不结块。",
            safetyNote = "按标准使用通常安全；二氧化硅不被人体吸收。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "potassium-ferrocyanide", "亚铁氰化钾", "抗结剂", "防止食盐结块",
            aliases = listOf("黄血盐钾", "Potassium ferrocyanide"), ins = "E536 / INS 536",
            commonFoods = listOf("食盐"),
            adi = "0–0.025 mg/kg 体重/日（以亚铁氰根计，JECFA）",
            useNote = "食盐抗结剂，用量极低。",
            safetyNote = "亚铁氰化钾中的氰基与铁结合得很稳定，不等于氰化钾；按标准使用不会释放出危险剂量的氰化物。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "calcium-carbonate", "碳酸钙", "抗结剂 / 营养强化剂", "抗结、补钙",
            aliases = listOf("Calcium carbonate"), ins = "E170 / INS 170",
            commonFoods = listOf("面粉", "乳制品", "钙强化食品", "口香糖"),
            adi = "未设限量 ADI（JECFA）",
            useNote = "也作为钙营养强化剂。",
            safetyNote = "按标准使用通常安全；过量补钙可能便秘或影响其他矿物质吸收。",
            sources = listOf(SOURCE_GB, SOURCE_JECFA)
        ),
        a(
            "caffeine", "咖啡因", "食品添加剂 / 功能性成分", "提神、增加苦味",
            aliases = listOf("Caffeine"), ins = "—",
            commonFoods = listOf("可乐型饮料", "能量饮料", "咖啡", "茶饮料"),
            adi = "JECFA 未制定数值 ADI；儿童、孕妇、哺乳期应限制摄入",
            useNote = "可乐型饮料和能量饮料中可能添加；标签应标示咖啡因含量。",
            safetyNote = "咖啡因可导致心悸、失眠、焦虑，个体差异大；儿童、孕妇、哺乳期、心律不齐或失眠人群应特别注意。能量饮料不宜与酒同饮或大量饮用。",
            sensitiveGroups = listOf("儿童", "孕妇/哺乳期", "心律不齐/失眠/焦虑人群"),
            risk = AdditiveRisk.CAUTION,
            sources = listOf(SOURCE_GB, "JECFA 咖啡因评估；各国儿童/孕妇摄入建议")
        ),
        a(
            "taurine", "牛磺酸", "营养强化剂", "能量饮料中的功能性成分",
            aliases = listOf("Taurine"), ins = "—",
            commonFoods = listOf("能量饮料", "保健食品"),
            adi = "未设数值 ADI（按 GB 14880 营养强化剂标准使用）",
            useNote = "人体可自身合成，也存在于海鲜。",
            safetyNote = "按标准强化通常安全；能量饮料的整体风险更多来自咖啡因和糖，而不是单独牛磺酸。",
            sources = listOf("GB 14880《食品安全国家标准 营养强化剂使用标准》")
        )
    )

    private val byIdMap: Map<String, Additive> = all.associateBy { it.id }

    /** 长别名优先，避免“硝酸钠”吃掉“亚硝酸钠”、“山梨酸”吃掉“山梨酸钾”。 */
    private val searchTerms: List<Pair<String, Additive>> =
        all.flatMap { ad -> (listOf(ad.name) + ad.aliases).map { it.lowercase() to ad } }
            .sortedByDescending { it.first.length }

    fun byId(id: String): Additive? = byIdMap[id]

    fun search(query: String): List<Additive> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        return all.filter { ad ->
            ad.name.lowercase().contains(q) ||
                ad.aliases.any { it.lowercase().contains(q) } ||
                ad.ins.lowercase().contains(q) ||
                ad.category.lowercase().contains(q) ||
                ad.commonFoods.any { it.lowercase().contains(q) } ||
                ad.function.lowercase().contains(q)
        }
    }

    /** 从一段配料文字中找出所有命中的添加剂（长名优先，匹配后抹掉避免重复命中）。 */
    fun findAllIn(text: String): List<Additive> {
        var work = text.lowercase().replace(" ", "").replace("　", "")
        val found = LinkedHashSet<Additive>()
        for ((term, ad) in searchTerms) {
            if (term.isEmpty()) continue
            if (work.contains(term)) {
                found.add(ad)
                work = work.replace(term, "□".repeat(term.length))
            }
        }
        return found.toList()
    }

    fun countIn(text: String): Int = findAllIn(text).size
}
