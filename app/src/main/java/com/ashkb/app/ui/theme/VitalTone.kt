package com.ashkb.app.ui.theme

import com.ashkb.app.domain.ClinicalThresholds

/**
 * 体征判色的唯一口径（v1.3.18 P3-19）：AppShell 首屏四格摘要与 WellnessScreen.VitalsHero
 * 此前各写一份逐字相同的 when，阈值一改就会分叉。这些函数是纯函数，单测直接钉住边界。
 */
fun temperatureTone(temp: Double?): StatusTone = when {
    temp == null -> StatusTone.Neutral
    temp >= ClinicalThresholds.FEVER_ALERT -> StatusTone.Danger
    temp >= ClinicalThresholds.FEVER_LOW -> StatusTone.Warning
    else -> StatusTone.Success
}

/** 血压判色：高于上限 Danger；收缩压 ≤ 低限 Warning；缺任一值不判定。 */
fun bloodPressureTone(sys: Int?, dia: Int?): StatusTone = when {
    sys == null || dia == null -> StatusTone.Neutral
    sys >= ClinicalThresholds.BP_HIGH_SYS || dia >= ClinicalThresholds.BP_HIGH_DIA -> StatusTone.Danger
    sys <= ClinicalThresholds.BP_LOW_SYS -> StatusTone.Warning
    else -> StatusTone.Success
}

/** 心率判色：越界 Warning；缺值不判定。 */
fun heartRateTone(hr: Int?): StatusTone = when {
    hr == null -> StatusTone.Neutral
    hr > ClinicalThresholds.HR_HIGH || hr < ClinicalThresholds.HR_LOW -> StatusTone.Warning
    else -> StatusTone.Success
}
