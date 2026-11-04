package com.nutrilens.engine

/**
 * 食品标准数据汇总。各品类分文件维护：
 * - [FOOD_STANDARDS_GENERAL]：通用标签/添加剂/污染物 + 乳制品 + 婴幼儿食品
 * - [FOOD_STANDARDS_CONDIMENT]：调味品 + 食用油
 * - [FOOD_STANDARDS_STAPLE]：粮食、肉蛋水产、豆制品、烘焙膨化
 * - [FOOD_STANDARDS_DRINK]：饮料、饮用水、糖果巧克力、坚果、蜂蜜、酒
 */
object FoodStandardsData {
    val all: List<FoodStandard> by lazy {
        (FOOD_STANDARDS_GENERAL + FOOD_STANDARDS_CONDIMENT + FOOD_STANDARDS_STAPLE + FOOD_STANDARDS_DRINK)
            .distinctBy { FoodStandardLibrary.normalize(it.code) }
    }
}
