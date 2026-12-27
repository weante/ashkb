package com.ashkb.app

import com.ashkb.app.AshkbApplication.Companion.KB_SEED_VERSION
import com.ashkb.app.AshkbApplication.Companion.SEED_FILES
import com.ashkb.app.AshkbApplication.Companion.SEED_FILES_EN
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.1.2（批次 18）：**「改了种子必须同时 bump `KB_SEED_VERSION`」的门**（第四份审查报告 §九）。
 *
 * ### 为什么需要这道门
 * `AshkbApplication.importKbSeedIfNeeded` 整体受 `prefs.getInt(KEY_SEED_VERSION, 0) >= KB_SEED_VERSION`
 * 门控：版本没提升，**已安装用户永远不会再核对一次**。种子刷新本身实现得谨慎
 * （`KbSeedRefresh` 字段级 diff、`user_note` 拷回），但「改了 JSON 忘了 bump 常量」这一件事
 * 没有任何拦截——结果是用户永久保留旧的（可能是错的）文本，且**不报任何错**。
 *
 * ### 这道门为什么不会假红
 * 它比对的是**两个必然同批改动的东西**：`KB_SEED_VERSION`（本次内容对应的版本号）
 * 与 [FINGERPRINTS] 里登记的内容指纹。二者若不同批更新，断言就红：
 *   · 改了种子、没 bump → 当前指纹对不上 `FINGERPRINTS[KB_SEED_VERSION]`（还是旧指纹）→ 红；
 *   · bump 了、没改表 → `FINGERPRINTS[新版本]` 不存在 → 红；
 *   · 两者都改 → 绿。
 * 指纹覆盖 [SEED_FILES] 的**全部**文件（与 `importKbSeedIfNeeded` 同一份清单），
 * 所以「只改一个文件」也算改动。
 *
 * ### 下一个人怎么用
 * 改了 `app/src/main/assets/kb_seed_*.json` 之后：
 * ① 把 `KB_SEED_VERSION` +1；② 在 [FINGERPRINTS] 里加一行 `新版本 to 新指纹`
 * （新指纹跑一次本测试失败时，断言消息里会打印当前值，复制即可）。
 */
class KbSeedVersionGateTest {

    /**
     * 版本 → 该版本对应的**内容指纹**。
     *
     * 只登记当前及历史版本，不预登记未来的——预登记等于把门提前拆掉。
     *
     * ⚠️ 同一份内容**可以**登记在两个版本下：`3` 就是这种「补闸」——
     * v1.0.70 往 `kb_seed_edu.json` 加了 `edu-005`、另一次提交改写了 `exc-004` 的文案，
     * 两次都**没有** bump `KB_SEED_VERSION`，于是所有已安装用户至今没跑过那一次核对
     * （`importKbSeedIfNeeded` 见到 `prefs >= 2` 就直接 return）：
     * `edu-005` 从未进过他们的库，`exc-004` 仍是旧文案。
     * 把闸门补开到 3，内容一个字节没改，但**这一批已安装用户会被重新核对一次**。
     */
    private val fingerprints: Map<Int, String> = mapOf(
        // 2 = v1.0.44 起的增量刷新版本；本表建立时的内容指纹。
        2 to "ecb509ea7b4ef0f671317e870993daa49a2cc8dd27b9c5967d4292dbe268c9ae",
        // 3 = v1.1.2（批次 18）补闸：把闸门补开到「当前内容」，让漏 bump 的那批用户被重新核对。
        3 to "ecb509ea7b4ef0f671317e870993daa49a2cc8dd27b9c5967d4292dbe268c9ae",
        // 4 = v1.1.2：`exc-004` 的 `source_url` 改指 Internet Archive 上**同一份 PDF** 的存档
        // （原 Versus Arthritis 链接已 302 到 /error/404），机构名随之改为 Arthritis UK。
        // 只有 `kb_seed_exc.json` 变了，其余四个种子文件字节不变。
        4 to "96e6771fa065b88e5f37e11c563f66b4611838d3cd5f55e6adbdd4d78df5c266",
        // 5 = v1.1.3（批次 19）：落实维护者的 5 项医学内容裁决 + 4 项无需医学判断的修订。
        // 五个种子文件**全部**有改动：itx（`itx-002` 类级化、`itx-012` 按 ACR 2022 拆两条）/
        // exc（`exc-001`/`exc-003` 诚实口径、`exb-004` 降 S4）/ fdg（`fdg-004` 降 S4）/
        // edu（两条阈值条目改标 SYS、`edu-th-002` 文案对齐实现）；emr 字节未变。
        5 to "e593d2ad60ecf1d53a084ee7bd1cb3b195aa75db3d7dd962162bcf3c11c3036c",
        // v1.1.4（批次 20）：分级重构——12 条 source_tier 按项目自定定义修正
        // （11 条患者组织/NHS 教育页 S1/S2 → S3；emr-005 是 PMC 期刊文，S1 → S2）
        6 to "1af5b57bc2c23b7b1e1bbe9cb8a0dd1c059103a938ccfbb62db3ca320a289b19",
        // v1.1.7（批次 21）：指南过期修正——edu-004 补 Front Med 2025 系统综述（PMC12457669）；
        // exb-005 补 EULAR 2018 运动建议的 PMID/DOI 与德语通俗版（PMC9832088）
        7 to "de930d634ed1660d13c06cd65df22fa7ec20e72bdea51024720dcb4b5cc57cad",
        // v1.1.7（批次 21）：知识库审计「问题 6/7/8」修正——fdg-006 分级冲突、itx-005/itx-011/itx-015 归档旧版标签换当前版、itx-003/itx-014/emr-001 出处名不实更正
        8 to "21411c19043bfe991a4f794f30c6b0d19077b2830a7322b6e8f1afe411e466ca",
        9 to "ea5aa652392046ddb972899d182b3abe9fca722722bba207762ad0c19497abf6",
        10 to "63c974077bd5e5c1bb5dc536ee0ee3adacbe708aa623613063ce2b802da38d19",
        11 to "9451c3c05fdcb3d2207cec9b5d7efe1d45f998ee72cfb74cd37331f5afd69e1b",
        12 to "8ef30e4b4a3fdde43b623aee657f577a6fa2bd8ecd52b8c61d847e1f256211bb",
        // 13 = v1.2.5 英文支持：新增 `assets/en/` 下 5 个英文种子，闸门同时纳入应用语言。
        // 指纹口径从「5 个中文种子」扩到「5 中 + 5 英」——见 [fingerprint]。
        // 中文种子本身一个字节未改；bump 是为了让英文设备首启拿到英文内容。
        13 to "b4a0dfaa236bb5823742d6f4671fb50c8d1c2c10d0b39946e8ea48555257e866",
        // 14 = v1.3.2 §7-B 真机走查：知识库种子**用户可见文案**卫生——
        // 去掉 Markdown `**`、✅/⚠️ 校对标记与内部标识（`checkup_items`、`profile.*`、`itx-00x` 等）。
        // 五个中英种子全部改文案，结构/受保护键/来源链接未动。
        14 to "6803699ce2d5ce2bfd8266a019a194de7af7bed5b8055d4dc69760b3ed5815a4",
        // 15 = v1.3.4（审查报告 · T14 第二半）：新增三条显式「待问医生」条目（edu-ask-001/002/003），
        // 中英各三条；只动 `kb_seed_edu.json`（中英），其余四对种子字节未变。
        15 to "e446e7cfb9cbb9ccccc9289fd3206bb2fa86f3dd818acec387275abe43398336",
        // 16 = v1.3.8（审查报告 B17/B19）：`emr-002` 删去没有入口的「medication_changes(pause) 快捷登记」；
        // `itx-010` 补 ACR 2022 Table 5 的 JAK 抑制剂窗口（前 1 周 / 后 4 周），中英同步；只动 itx、emr 两份。
        16 to "581ee5b6c5881663b260e4481e79e0652b5b28435476d8cac8055804b23fb76c",
        // 17 = v1.3.12（审查报告 B17 余量）：51 条中英知识库的「app 行为承诺」逐条核对后的最小修改——
        // 47 条 WRONG 共 92 处文案：无入口的引导删除或改为如实描述，app_link 改为应用现状；
        // `itx-012` 非活疫苗提示保留为医嘱提醒句。五个中英种子全部有改动。
        17 to "fd66a2e68761491c5f29f1f229215666f98043b4d4cd5ecf94de74f1b37a2919",
    )

    /** 单测工作目录是模块目录（`app/`），与 `MedicationInteractionChainTest` 同一约定。 */
    private fun assetFile(name: String): File {
        val candidates = listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name"))
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到种子文件 $name（单测工作目录=${File(".").absolutePath}）")
    }

    /**
     * 全部种子文件的 SHA-256（文件名单独并入摘要，改名也要被看见）。
     *
     * v1.2.5：口径从「[SEED_FILES]」扩到「[SEED_FILES] + [SEED_FILES_EN]」。
     * 只盖中文那份的话，英文种子被改动（或漏译、漏文件）不会让任何东西变红——
     * 而它同样是「已装用户看不到的静默缺口」，正是这道门要防的东西。
     * 两份都用 [assetFile] 读盘，所以 `assets/en/` 少一个文件时这里会直接报错，而不是静默跳过。
     */
    private fun fingerprint(): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (name in SEED_FILES + SEED_FILES_EN) {
            md.update(name.toByteArray())
            md.update(assetFile(name).readBytes())
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    @Test
    fun `改了种子内容必须同时 bump KB_SEED_VERSION`() {
        val recorded = fingerprints[KB_SEED_VERSION]
        assertNotNull(
            "KB_SEED_VERSION = $KB_SEED_VERSION 在指纹表里没有登记。" +
                "改了种子内容就必须 bump 版本并加一行指纹（第四份审查报告 §九）",
            recorded,
        )
        val current = fingerprint()
        assertEquals(
            "种子内容与 KB_SEED_VERSION = $KB_SEED_VERSION 不匹配（当前指纹 $current）。" +
                "若你确实改了种子：先把 KB_SEED_VERSION +1，再把 $current 登记进 fingerprints。" +
                "若你没改种子：说明这次内容变更是别处漏了 bump。",
            recorded,
            current,
        )
    }

    /**
     * 指纹表自身的形状：版本从 2 起**连续**、指纹是 64 位小写十六进制、
     * 且**不预登记未来版本**（`KB_SEED_VERSION` 必须是表里最大的那个）。
     *
     * 「预登记」为什么危险：表里有了 `4 to ...`，就等于允许先改内容、后补版本号——
     * 而那正是这道门要拦的事。连续性则保证「每 bump 一次就登记一行」，不会跳号。
     */
    @Test
    fun `指纹表连续且不预登记未来版本`() {
        assertTrue("指纹表为空", fingerprints.isNotEmpty())
        val versions = fingerprints.keys.sorted()
        assertEquals("指纹表的版本号应从 2 起连续：$versions", (2..versions.last()).toList(), versions)
        for ((version, digest) in fingerprints) {
            assertTrue("版本 $version 的指纹不是 64 位小写十六进制：$digest", digest.matches(HEX64))
        }
        assertEquals(
            "KB_SEED_VERSION 不能大于指纹表里最大的已登记版本（别预登记未来的版本）",
            versions.last(),
            KB_SEED_VERSION,
        )
    }

    private companion object {
        val HEX64 = Regex("^[0-9a-f]{64}$")
    }
}
