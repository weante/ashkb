# KNOWN-GAPS — 无法从代码或测试推导的判断类约束

只记三类东西：设备/平台行为、已裁决的取舍、以及测试覆盖为零的风险区。凡是能写成断言的一律不写在这里。

## 设备 / 平台行为（代码里看不出，必须靠实机）
- 小米/MIUI：每个通知渠道需要**两个**开关分别打开；MIUIOP 的 appop `10020`（锁屏显示）/ `10021`（后台弹出界面）/ `10014`（自启动）默认是 Uid-mode ignore，必须用户手动放行。
- `fullScreenIntent` 只在锁屏状态下才会接管亮屏；权限「已授予」不等于「已生效」，需实测。
- PowerShell 5.1 下加载**含中文**的脚本必须存成带 BOM 的 UTF-8（否则按 GBK 代码页解析失败，如 tools/verify-doc-hygiene.ps1）。

## 已裁决的取舍（有原因的「不做」）
- U-03：`KbDetailDialog` 是独立 Window 的 Dialog，`sharedBounds` 无法跨窗口共享元素，因此该动效不做。
- U-04：玻璃拟态要求「自绘 + 动画 + 模糊」三者叠加，该组合在当前实现下不可行，因此不做。
- 复诊报告 PDF「严重偏离」阈值 `20%` 是**工程占位值**，需维护者/医学确认，不是医学结论。
- 补剂按槽位打卡 UI 尚未实现。

## 覆盖为零的风险区（值得优先补测试）
- `restore()` 的失败注入分支
- `webdav_config` 明文凭据迁移
- 跨设备恢复
- 附件级联删除的磁盘分支
- `DateProvider` start/stop 广播

## 发布流程（非代码知识）
- 用 annotated tag + `gh` CLI；本机需代理 `127.0.0.1:7897` 且 HTTP/1.1。
- release 构建必须有真实 keystore，除非显式设置 `ASHKB_ALLOW_DEBUG_SIGNING=1`（会直接被 `taskGraph.whenReady` 拦下）。
