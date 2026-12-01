package com.fj.x3proot

import android.os.Bundle
import com.fj.x3proot.core.AppCtx
import com.fj.x3proot.core.HistoryStore
import com.fj.x3proot.core.LogBus
import com.fj.x3proot.core.RunRecord
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import com.fj.x3proot.ui.AppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppCtx.ctx = applicationContext
        LogBus.init(applicationContext)

        // 上次没跑完（多半是内核崩溃把手机带重启了）→ 补一条「中断」记录，别让失败被吞掉
        val inflight = HistoryStore.takeInflight(this)
        if (inflight > 0L) {
            HistoryStore.add(
                this,
                RunRecord(
                    ts = inflight,
                    ok = false,
                    reason = "上次运行被中断（内核崩溃 / 手机重启），这次是重启后重新开始的",
                    elapsedMs = 0
                )
            )
            LogBus.err("[!] 上次提权没有正常结束，多半是内核崩溃导致手机重启；日志已保留，可以往上翻看")
        }

        LogBus.ok("LkyRT 启动")

        // 开机时长记录：只在 0-90 秒这段有意义（超过 90 秒不记）
        val upSec = android.os.SystemClock.elapsedRealtime() / 1000
        if (upSec in 0..90) {
            LogBus.ok("[boot] 开机 " + upSec + "s（" + (90 - upSec) + "s 后可提权）")
        }
        setContent {
            val controller = remember { ThemeController() }
            MiuixTheme(controller = controller) {
                AppRoot()
            }
        }
    }
}