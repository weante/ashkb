package com.ashkb.app.domain

/**
 * v1.3.13（Zcode 审计 P1-8）：体重与体测的可信区间——界面校验与仓储兜底共用同一组数。
 *
 * 与 `VitalsSheet` 的体温/血压/心率区间同一思路：明显不可能的数值（如 0 kg、9999 ℃）
 * 多半是输错单位或误触小数位，放行只会污染趋势图与报表。
 */
internal object BodyLimits {
    val weightKg = 20.0..500.0
    val heightCm = 50.0..250.0
    val girthCm = 30.0..300.0
    val bmi = 8.0..100.0
    val feverTempC = 30.0..45.0
    val morningStiffnessMin = 0..1440

    fun weightOk(kg: Double): Boolean = kg.isFinite() && kg in weightKg
    fun heightOk(cm: Double): Boolean = cm.isFinite() && cm in heightCm
    fun girthOk(cm: Double): Boolean = cm.isFinite() && cm in girthCm
    fun bmiOk(value: Double): Boolean = value.isFinite() && value in bmi
    fun feverTempOk(temp: Double): Boolean = temp.isFinite() && temp in feverTempC
    fun morningStiffnessOk(min: Int): Boolean = min in morningStiffnessMin
}
