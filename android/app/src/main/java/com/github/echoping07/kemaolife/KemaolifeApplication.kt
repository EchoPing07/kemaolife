package com.github.echoping07.kemaolife

import android.app.Application
import com.github.echoping07.kemaolife.data.Bridge

/**
 * 进程级共享容器：主界面与桌面小组件共用同一个 [Bridge]。
 *
 * 为什么要共享：Go 门面（`Kemaolife.init`）本身是进程级全局单例；
 * 如果小组件在跨周读本地快照时单独建一个 `Bridge` 并以空凭据重新 `init`，
 * 会把主界面已初始化的凭据会话冲掉。共享实例 + `ensureReady` 能保证只在尚未初始化时兜底一次。
 */
class KemaolifeApplication : Application() {
    val bridge: Bridge by lazy { Bridge(this) }
}
