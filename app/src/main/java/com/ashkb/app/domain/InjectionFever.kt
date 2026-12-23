package com.ashkb.app.domain

import java.util.Locale

/**
 * v1.3.3（审查 B15 / T13）：注射打卡前的**发热软提示**。
 *
 * 背景：生物制剂注射前若有发热 / 感染，指南要求先咨询医生再决定是否注射（同
 * `med_postpone_infection_warning` 的口径）。此前应用只有体温 ≥ 38.5℃ 的**警报**
 * （[ClinicalThresholds.FEVER_ALERT]），且它只是横幅——用户在今日页直接点「已服用」
 * 打卡注射时，没有任何一步会停下来问一句。
 *
 * 本提示**只提示、不阻断**：体温读数 ≥ [INJECTION_DAY_FEVER] 时，弹一层确认
 * （「今天体温 X℃，仍要记录注射吗？」），选「仍然记录」照常写库；选「取消」则不写。
 * 阈值刻意低于警报线：38.0–38.4℃ 还没到要拉警报的程度，但作为注射前的确认点足够
 * 保守——宁可在低热区间多问一句，也不放过一次真正的发热。
 *
 * 阈值依据：37.3–38.0℃ 是低热区间（[ClinicalThresholds.FEVER_LOW]），把提示设在
 * 37.3 会因为正常体温波动天天弹（用户会学会无脑点掉，警报失效）；设在 38.5 又会
 * 与警报线重合，等于把「先确认」的机会让给已经触发的警报。
 */
object InjectionFever {

    /** 注射途径（与 `Medication.route` 的库内值一致；判定只看它，不看药名）。 */
    const val ROUTE_INJECTION = "injection"

    /**
     * 注射日体温达到该值即提示（℃）。
     *
     * 默认 38.0：低于 [ClinicalThresholds.FEVER_ALERT]（38.5，警报线）、高于
     * [ClinicalThresholds.FEVER_LOW]（37.3，低热线）——落在两者之间做注射前的确认点。
     */
    const val INJECTION_DAY_FEVER = 38.0

    /**
     * 是否该在注射打卡前弹提示。
     *
     * @param route 药品途径（`Medication.route`）
     * @param temperature 当日最近一次体温读数；**无记录返回 false**（没有体温数据就没有
     *                    可提示的东西，不能因为「没测」就拦人）
     */
    fun shouldPrompt(route: String, temperature: Double?): Boolean =
        route == ROUTE_INJECTION && temperature != null && temperature >= INJECTION_DAY_FEVER
}

/**
 * 提示的展示数据（温度已按 `Locale.US` 保留一位小数格式化，UI 不再各自拼字符串）。
 *
 * 纯数据类 + 伴生工厂：判定逻辑全在 [InjectionFever]，单测直接打这个工厂。
 */
data class InjectionFeverPrompt(
    val temperature: Double,
    val temperatureText: String,
) {
    companion object {
        /** 不满足 [InjectionFever.shouldPrompt] 时返回 `null`（调用方据此直接放行打卡）。 */
        fun prompt(route: String, temperature: Double?): InjectionFeverPrompt? {
            if (temperature == null || !InjectionFever.shouldPrompt(route, temperature)) return null
            return InjectionFeverPrompt(
                temperature = temperature,
                temperatureText = String.format(Locale.US, "%.1f", temperature),
            )
        }
    }
}
