package com.github.echoping07.kemaolife.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.github.echoping07.kemaolife.data.DEFAULT_UI_STYLE
import com.github.echoping07.kemaolife.data.UiStyle

/**
 * 集中式业务语义色板（覆盖 Miuix `Colors` 缺失的 `success` / `warning` / `info` 及双风格一致的状态语义）。
 *
 * 用于校园网三态（在线 / 未认证 / 离线）、电费低电量预警、成绩及格 / 不及格 / 未评教、
 * 借阅临期 / 逾期与请求日志状态码徽标；禁止在业务页面散写硬编码 `Color(0x...)`。
 */
@Immutable
internal data class AppSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val onNeutralContainer: Color,
)

private val LightSemanticColors = AppSemanticColors(
    success = Color(0xFF1F7A4C),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDDF5E7),
    onSuccessContainer = Color(0xFF0E4429),
    warning = Color(0xFF9A5B00),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFECC7),
    onWarningContainer = Color(0xFF4F2D00),
    info = Color(0xFF1B64C8),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFDCEBFF),
    onInfoContainer = Color(0xFF0D356E),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF5F1412),
    neutral = Color(0xFF63686E),
    neutralContainer = Color(0xFFE9ECEF),
    onNeutralContainer = Color(0xFF2B2F33),
)

private val DarkSemanticColors = AppSemanticColors(
    success = Color(0xFF6DD59C),
    onSuccess = Color(0xFF06371F),
    successContainer = Color(0xFF143C27),
    onSuccessContainer = Color(0xFFC7F4DA),
    warning = Color(0xFFFFC266),
    onWarning = Color(0xFF442600),
    warningContainer = Color(0xFF4A2E07),
    onWarningContainer = Color(0xFFFFE5B8),
    info = Color(0xFF8AB8FF),
    onInfo = Color(0xFF0A2E63),
    infoContainer = Color(0xFF163560),
    onInfoContainer = Color(0xFFD6E6FF),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5C0D0D),
    errorContainer = Color(0xFF5C1A19),
    onErrorContainer = Color(0xFFFFDAD6),
    neutral = Color(0xFFA0A6AC),
    neutralContainer = Color(0xFF2B2F34),
    onNeutralContainer = Color(0xFFDCE0E5),
)

private val MiuixLightSemanticColors = LightSemanticColors.copy(
    error = Color(0xFFE94634),
    errorContainer = Color(0xFFFDECE9),
    onErrorContainer = Color(0xFF7A1D13),
)

private val MiuixDarkSemanticColors = DarkSemanticColors.copy(
    error = Color(0xFFFF6E60),
    errorContainer = Color(0xFF4C1C18),
    onErrorContainer = Color(0xFFFFD8D4),
)

internal fun appSemanticColors(dark: Boolean, uiStyle: UiStyle): AppSemanticColors = when {
    dark && uiStyle == UiStyle.MIUIX -> MiuixDarkSemanticColors
    !dark && uiStyle == UiStyle.MIUIX -> MiuixLightSemanticColors
    dark -> DarkSemanticColors
    else -> LightSemanticColors
}

/** 当前生效的全局界面风格，供 `ui/kit/` 契约原语与双写门面读取。 */
internal val LocalUiStyle = staticCompositionLocalOf { DEFAULT_UI_STYLE }

/** 当前实际生效的深浅色状态，由 `KemaolifeTheme` 统一解析后提供。 */
internal val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** 当前生效的集中式业务语义色板，随深浅色与全局界面风格自动同步。 */
internal val LocalAppSemanticColors = staticCompositionLocalOf { MiuixLightSemanticColors }

/**
 * 当前设备与偏好共同决定的 Miuix 顶底栏模糊激活态：
 * 仅当 `miuixBlurEnabled == true` 且设备支持 `RuntimeShader`（Android 13+）时为 `true`。
 */
internal val LocalMiuixBlurActive = staticCompositionLocalOf { false }
