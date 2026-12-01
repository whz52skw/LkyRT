package com.fj.lkyrt.core

object Cleaner {
    /** 只清 /data/local/tmp 下的部署残留，不碰任何分区 */
    fun clean(ch: ShellChannel): String {
        val script = """
            rm -f ${Device.ENGINE_PATH} 2>/dev/null
            rm -f ${Device.RUN_LOG} 2>/dev/null
            rm -f ${Chain99491.BIN_PATH} 2>/dev/null
            rm -f ${Chain99491.RUN_LOG} 2>/dev/null
            rm -f ${Chain99491.KO_PATH} 2>/dev/null
            rm -f ${Chain99491.KSUD_STAGE} 2>/dev/null
            rm -f ${Device.KSUD_PATH} 2>/dev/null
            rm -f /data/local/tmp/.lkyrt_* 2>/dev/null
            rm -f /data/local/tmp/.w61258-* 2>/dev/null
            rm -f /data/local/tmp/ko.bin 2>/dev/null
            rm -rf /sys/kernel/tracing/instances/rd 2>/dev/null
            echo CLEANED
        """.trimIndent()
        val r = ch.exec(script, 30)
        return if (r.out.contains("CLEANED")) "已清理" else "清理失败: " + r.out.trim().take(120)
    }
}