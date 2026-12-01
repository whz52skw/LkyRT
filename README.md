# LkyRT · vivo X300 一键临时 Root

> **2026-12-02 更新：现在已经内置两条漏洞链，默认先跑更快的 99491。**
> 详单见下面「两条链」一节，以及 `docs/08`–`docs/10` 三篇关于 99491 的记录。

一个给 **vivo X300（PD2509 / V2509A，内核 6.12.58）** 用的一键提权 App。
点一下按钮，走完内核漏洞链，拿到 **临时 root**，并把 KernelSU 管理器（SukiSU Nova）拉到可用状态。

> **直接下载已编译的 APK**：[Releases · v1.0.0](https://github.com/whz52skw/LkyRT/releases/latest)

> 不需要解锁 Bootloader，不改分区，不刷机，不装 Magisk 模块。
> 代价是：**root 只活到下次重启**，而且这是内存里的提权，重启就没。

---

## 两条链

| 链路 | 耗时 | 特点 |
|---|---|---|
| **99491 · 主链**（默认） | 8–20 秒 | wacom HID 兄弟设备 UAF；模块加载后由 App 用 `ksud late-load` 补齐 userspace，`su` / MT 管理器都可用 |
| **98260 · 备用** | 30–90 秒 | 定时器 UAF；模块走 KernelSU 正规加载；偶发内核崩溃，崩了要重启再等 90 秒 |

自动模式会先跑 99491，不成再退 98260。

### root 之后要不要重启

**不要硬重启**（会丢 root）。想让 Zygisk / LSPosed 模块生效，点 App 里的
**「软重启激活模块」**：它只重启框架（zygote / system_server），内核模块不受影响，
root 还在，模块随 zygote 重新加载 —— 这是临时 root 下唯一能同时要 root 和 Zygisk 的做法。

---

## 它到底干了什么

```
点「一键提权」
   → 检查开机满 90 秒（太早不给跑，引擎起不来）
   → 检查内核字符串是否为 6.12.58-android16-6-g7dd0640b94c9-abogki583693127-4k
   → 把漏洞引擎（95,416 字节，静态编译）推进 /data/local/tmp
   → 从你手机上的 SukiSU Nova 安装包里，现场抽出它自带的 ksud
   → 设好 X3P_* 环境变量，启动引擎
   → 引擎用 CVE-2026-98260 拿到内核写原语，伪造 cred，把 uid 打成 0
   → 把 Nova 自带的内核模块 finit_module 塞进内核
   → 初始化 ksud，验证 su
   → 杀掉后台那个还停在「未安装」状态的 Nova，重新冷启动
```

约 30–90 秒，全程有逐步骤播报：现在在哪一步、在等什么、是不是卡了、要不要重启，都写在日志里。

---

## 支持范围（很窄，别乱装）

| 项目 | 值 |
|---|---|
| 机型 | vivo X300（PD2509 / V2509A），X300 Pro 未验证 |
| 内核 | `6.12.58-android16-6-g7dd0640b94c9-abogki583693127-4k` |
| 系统 | OriginOS 6 / Android 17（`17.1.13.6.W10` 这一线） |
| 管理器 | SukiSU Nova（`com.sukisu.nova`），必须已安装 |
| 前提 | Shizuku 或 Stellar 已连上（App 内「检测 Shell」会自己判断） |

内核字符串不匹配会直接拒绝执行——这不是限制器，是保护：用错内核的引擎有概率直接把手机干重启。

---

## 成功率与代价（先说清楚）

- **成功率大约五成。** 撞上内核 panic，手机会自己重启，重启完再来一次即可。
- **每次重启都要重新点。** 这是临时 root 的固有属性，不是 bug。
- **Zygisk 需要二次重启。** 加载完 NyaZygisk 想生效，得重启一次——但重启就又没 root 了，这是个死结，目前无解。
- **不动分区。** 全程只读块设备、只写 `/data/local/tmp`、只改内核内存。

---

## 使用

1. 装 `release/LkyRT-1.0.0-debug.apk`（debug 签名，正式版自签）。
2. 装 **SukiSU Nova**；用 Shizuku（或 Stellar）把 LkyRT 的 shell 通道连上。
3. 手机**重启后等满 90 秒**，打开 LkyRT，点「一键提权」。
4. 看着日志走完六步。成功会显示 `su 可用，root 到手 ✓` 并自动拉起 Nova。
5. 想去掉 root：重启手机即可。

---

## 仓库内容

| 目录 | 内容 |
|---|---|
| `app/` | 完整 Gradle 工程（Kotlin + Compose Material3/Miuix），可直接 `assembleDebug` |
| `app/src/main/assets/engine` | 漏洞引擎二进制（95,416 字节，静态链接 aarch64） |
| `docs/01-漏洞原理.md` | CVE-2026-98260 的成因、修复点、本机为何仍受影响 |
| `docs/02-提权链路.md` | 从 tracefs 泄漏 KASLR 到裸装 LKM 的六步全过程 |
| `docs/03-逆向与适配.md` | 引擎与 App 的对接口（X3P_*）、ksud 抽取、Nova 冷启动的坑 |
| `docs/04-应用实现.md` | 本项目自己的代码结构、六步状态机、日志落盘、中断标记 |
| `docs/05-常见问题.md` | 卡住 / 崩溃 / 未安装 / 成功率 / 重启循环，逐条答案 |
| `docs/06-Bootloader研究.md` | 顺带的 BL 静态分析：secure token、lk 证书链、SBC、为什么改不了 |
| `release/` | 已编译好的 APK |

---

## 关于第三方组件

本项目的 App 代码是自己写的，但**漏洞引擎二进制来自第三方 App「拾玥越狱」**（原包 `com.shiyue.jb` 6.90.0，2026-11-30 版）。
我们**一个字节都没有改**它（sha256 `39b764f13dfa2fd0a99c1e0ce1eafde1d4e5f4df7b1aa82e498bfc15ba4bade8`），
本项目做的是：把它自动化、补上它缺的环境变量、并把与 Nova 的对接流程补正确。

`app/src/main/assets/` 下的 `nova.apk`、`shizuku.apk`、`stellar.apk` 是它们各自官方发布的安装包，仅作「一键装齐环境」用；版权归各自作者，遵守其原始开源协议（KernelSU 系 GPL/Apache-2.0，Shizuku Apache-2.0，Stellar MIT）。

---

## 构建

见 [`BUILD.md`](BUILD.md)。需要 JDK 21 + Android SDK 35 + Gradle 8.13，`assembleDebug` 直接出包。

## 许可

本项目自有代码：MIT（见 `LICENSE`）。
引擎二进制的权利归原作者，不在本许可范围内。

---

## 已知的真话

- 这不是「破解」，是内核漏洞利用。它的稳定性由漏洞本身决定，不由代码质量决定。
- 五成失败率里，绝大多数是内核 panic → 自动重启，不会变砖（因为没写任何分区）。
- 不要指望它变成永久 root。要永久 root 得解 BL，而 vivo 不给解（见 `docs/06`）。
---

## 本次构建

- 版本：**v1.1.0**（versionCode 2 / versionName 1.1.0，双链 + 软重启激活模块）
- APK：`release/LkyRT-1.1.0-debug.apk`，55,204,198 字节
- SHA-256：`1025459EA41D91DD4E96EE03A2DA38514B2CA1C246D7A7EF89FC0C25DA692763`
- 该 APK 与 Release 页附件、真机安装包**三处 sha256 完全一致**，可自行 `sha256sum` 校对。
