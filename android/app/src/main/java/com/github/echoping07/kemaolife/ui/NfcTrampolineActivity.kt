package com.github.echoping07.kemaolife.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.github.echoping07.kemaolife.R
import com.github.echoping07.kemaolife.data.NfcTagStore

/**
 * NFC 桌面快捷方式的透明中转 Activity（与 [PickupTrampolineActivity] 同模式）：
 * 无界面、不进最近任务、不初始化 Go 门面、0 网络请求。
 *
 * Intent 只接受本地记录 ID（[EXTRA_TAG_ID]），从应用私有存储校验并取出已保存的 NFC 记录后触发，
 * 严禁直接执行外部传入的任意 URI，防止成为开放跳转跳板。
 */
class NfcTrampolineActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tagId = resolveTagId(intent?.action, intent?.getStringExtra(EXTRA_TAG_ID))
        if (tagId != null) {
            val record = NfcTagStore(this).findById(tagId)
            if (record == null) {
                Toast.makeText(this, R.string.nfc_shortcut_deleted_hint, Toast.LENGTH_SHORT).show()
            } else if (!triggerNfcTag(this, record)) {
                Toast.makeText(
                    this,
                    getString(R.string.nfc_trigger_failed, record.name),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
        finish()
        disableTransitions()
    }

    @Suppress("DEPRECATION")
    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val ACTION_TRIGGER_NFC = "com.github.echoping07.kemaolife.action.TRIGGER_NFC_TAG"
        const val EXTRA_TAG_ID = "nfc_tag_id"

        internal fun buildIntent(context: Context, tagId: String): Intent =
            Intent(context, NfcTrampolineActivity::class.java).apply {
                action = ACTION_TRIGGER_NFC
                putExtra(EXTRA_TAG_ID, tagId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }

        internal fun resolveTagId(action: String?, extra: String?): String? {
            if (action != null && action != ACTION_TRIGGER_NFC) return null
            val trimmed = extra?.trim().orEmpty()
            return trimmed.takeIf { it.isNotEmpty() && it.length <= 128 }
        }
    }
}
