package com.ashkb.app.domain

/**
 * v1.3.13（Zcode 审计 P1-8）：**用户可输入的数值解析**——只接受有限的十进制数字。
 *
 * 背景：`String.toDoubleOrNull()` 会接受 `"NaN"`、`"Infinity"`、`"-Infinity"` 以及带
 * 十六进制浮点前缀的写法（如 `"0x1p3"`）。这些值一旦落库，图表坐标会被 NaN 传染成空白，
 * 判读函数（[LabBoundary.judge]）会把 NaN 当作「不越界」而判成正常。
 *
 * 这里用「只允许十进制（可带小数 / 指数 / 正负号）」的整串正则挡住非数字写法；
 * 解析后再要求 `isFinite()`，挡住溢出成无穷大的极端输入。空串、全角数字、带单位文本
 * 一律返回 null（调用方按「没填」处理）。
 */
private val DECIMAL_NUMBER = Regex("^[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?$")

/** 有限十进制 Double；不是数字、不是有限值时为 null。 */
internal fun String.toFiniteDoubleOrNull(): Double? {
    val s = trim()
    if (!DECIMAL_NUMBER.matches(s)) return null
    return s.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/** 有限十进制 Float；不是数字、不是有限值时为 null。 */
internal fun String.toFiniteFloatOrNull(): Float? {
    val s = trim()
    if (!DECIMAL_NUMBER.matches(s)) return null
    return s.toFloatOrNull()?.takeIf { it.isFinite() }
}
