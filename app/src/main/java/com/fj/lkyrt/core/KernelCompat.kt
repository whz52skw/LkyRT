package com.fj.lkyrt.core

/**
 * 内核识别、载荷匹配、以及「哪条漏洞在哪个内核/系统上能用」的对照表。
 *
 * 以前是写死一个内核（6.12.58-g7dd0640b94c9），换个版本就直接拒跑。
 * 现在改成查表：从 `uname -r` 里取构建号（`g` 后面那串）和 abogki 号，
 * 命中哪一条就用哪一条的载荷。
 *
 * 为什么表里没有的内核一定要拒：
 * 这些载荷是**按构建定死常量**编出来的（struct 偏移、符号位置、参数结构），
 * 换一个构建拿同一份去跑，轻则没反应，重则直接内核 panic —— 而 panic 之后
 * 这台机器不一定救得回来。所以宁可停下来报"不认识"，也不硬试。
 */
object KernelCompat {

    data class Build(
        /** `uname -r` 里 `-g` 后面那串，例如 g7dd0640b94c9 */
        val hash: String,
        /** 备用匹配：abogki 后面的号，例如 abogki583693127 */
        val abogki: String,
        /** 主版本号，例如 6.12.58 */
        val ver: String,
        /** assets 里的载荷文件名 */
        val asset: String,
        /** 给人看的机型 / 系统名 */
        val name: String,
        /** 系统版本号，例如 17.1.13.6 */
        val system: String,
        /** 99491 在这条构建上能不能用 */
        val w61: Boolean,
        /** 98260 在这条构建上能不能用 */
        val t98260: Boolean,
        /** 可信度说明 */
        val note: String
    )

    /**
     * 已知构建表。**只有真的拿到了对应载荷的才往里加**，
     * 不要按"差不多同族"去猜，猜错就是 panic。
     */
    val BUILDS: List<Build> = listOf(
        Build(
            hash = "g7dd0640b94c9",
            abogki = "abogki583693127",
            ver = "6.12.58",
            asset = "exp61258",
            name = "X300 / X300 Pro · 13.6",
            system = "17.1.13.6",
            w61 = true,
            t98260 = true,
            note = "两条都实测通过（99491 反复跑通；98260 在 13.6 上是备用链）"
        ),
        Build(
            hash = "g653286294e02",
            abogki = "abogki584972954",
            ver = "6.12.81",
            asset = "exp653286",
            name = "X300 / X300 Pro · 13.12",
            system = "17.1.13.12",
            w61 = true,
            t98260 = false,
            note = "99491 已实测通过（2026-12-13）；98260 的引擎按 6.12.58 编的，这个构建上不要选"
        ),
        Build(
            hash = "gdf8d34cadbf7",
            abogki = "abogki584560711",
            ver = "6.12.58",
            asset = "exp61258_gdf8",
            name = "X300 Ultra",
            system = "（版本未知）",
            w61 = true,
            t98260 = false,
            note = "99491 载荷已内置但没实机验证过；98260 不适用"
        )
    )

    data class Profile(
        /** 完整的 uname -r */
        val raw: String,
        /** 命中的构建，null = 不认识 */
        val build: Build?,
        /** android16-6.12 这种 KMI 串，给 KernelSU 用 */
        val kmi: String
    ) {
        val supported: Boolean get() = build != null
    }

    fun detect(raw: String = Device.kernelVersion()): Profile {
        val hit = BUILDS.firstOrNull { b ->
            raw.contains(b.hash) || (b.abogki.isNotBlank() && raw.contains(b.abogki))
        }
        return Profile(raw = raw, build = hit, kmi = kmiOf(raw))
    }

    /** `6.12.58-android16-6-g7dd...` → `android16-6.12` */
    fun kmiOf(raw: String): String {
        val and = Regex("""android(\d+)""").find(raw)
            ?.let { "android" + it.groupValues[1] } ?: "android16"
        val ver = Regex("""(\d+)\.(\d+)\.""").find(raw)
            ?.let { it.groupValues[1] + "." + it.groupValues[2] } ?: "6.12"
        return and + "-" + ver
    }

    /** 这条链在这个内核上能不能用 */
    fun supports(p: Profile, kind: ChainKind): Boolean {
        val b = p.build ?: return false
        return when (kind) {
            ChainKind.W61 -> b.w61
            ChainKind.T98260 -> b.t98260
        }
    }

    fun whyNot(p: Profile, kind: ChainKind): String = when (kind) {
        ChainKind.W61 -> "这个构建没有对应载荷，硬跑会打崩内核"
        ChainKind.T98260 -> "98260 只服务 6.12.58（13.6）；当前是 " +
            (p.build?.ver ?: "未知内核") + "，常量对不上"
    }

    /** 首页/日志里那一行说明 */
    fun describe(p: Profile): String =
        p.build?.let { it.name + " · " + it.ver + " · " + it.asset }
            ?: ("未知构建：" + p.raw)

    /** 一条链都没得跑时，给用户的下一步 */
    fun knownList(): String = BUILDS.joinToString("、") { it.hash + "(" + it.ver + ")" }

    // ── 给界面用的「哪条漏洞在哪个内核/系统上能用」对照 ────────────────────────

    data class Avail(
        val name: String,
        val system: String,
        val ver: String,
        val hash: String,
        val w61: Boolean,
        val t98260: Boolean,
        val current: Boolean,
        val note: String
    )

    /** 当前内核排第一，其余按表顺序 */
    fun availability(p: Profile = detect()): List<Avail> = BUILDS
        .map { b ->
            Avail(
                name = b.name,
                system = b.system,
                ver = b.ver,
                hash = b.hash,
                w61 = b.w61,
                t98260 = b.t98260,
                current = b.hash == p.build?.hash && b.abogki == p.build?.abogki,
                note = b.note
            )
        }
        .sortedByDescending { it.current }

    /** 一条链在表里所有构建上的可用情况，用一句话说完 */
    fun summary(kind: ChainKind): String = when (kind) {
        ChainKind.W61 -> "6.12.58（13.6 / X300 Ultra）、6.12.81（13.12）都能用"
        ChainKind.T98260 -> "只有 6.12.58（13.6）能用；6.12.81（13.12）上不能用"
    }
}