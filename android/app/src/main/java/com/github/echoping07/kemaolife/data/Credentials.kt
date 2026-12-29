package com.github.echoping07.kemaolife.data

/**
 * 设置页里的全部凭据字段（docs/android.md tab4）。
 *
 * 分域与文档一致：
 *  - 教务：学号 + 密码 + 自动同步间隔
 *  - 电费：支持 1–6 栋 / 11 栋（`wanxiao`，完美校园）与 7–10 栋（`qydkcz`，清远电控）；
 *    默认继承教务账号与密码，关闭后独立填写电费学号（`qydkcz` 同时填写独立电费密码，绝不混用教务密码）；
 *    `qydkcz` 另需微信电费凭证与房间号（`<楼栋>-<房间>`，链接含 meterId 时可由 Go 补全），`wanxiao` 另配学校代码
 *  - 图书馆：独立账号 + 密码，不复用教务密码
 *  - 校园网：独立账号 + 密码，不复用教务密码
 */
data class Credentials(
    val studentId: String = "",
    val eduPassword: String = "",
    /** 电费楼栋体系："wanxiao"（1–6 栋 / 11 栋，默认）| "qydkcz"（7–10 栋）。 */
    val electricityProvider: String = ELECTRICITY_PROVIDER_WANXIAO,
    /** 电费继承教务账号与密码（设置页默认打开）。 */
    val electricityInheritEducation: Boolean = true,
    /** 关闭继承后电费单独使用的学号；继承时恒为空。 */
    val electricityStudentId: String = "",
    /** 关闭继承后 7–10 栋电费单独使用的密码；继承时恒为空，绝不混用教务密码。 */
    val electricityPassword: String = "",
    /** 7–10 栋宿舍房间号（格式 `<楼栋>-<房间>`），经 Keystore 加密存储，恒脱敏。 */
    val electricityRoom: String = "",
    /** 7–10 栋微信电费凭证（链接 / openId / 24 位 wechatUserId），经 Keystore 加密存储，恒脱敏。 */
    val electricityWechatId: String = "",
    val customerCode: String = DEFAULT_CUSTOMER_CODE,
    /** 图书馆独立账号与密码（一般为学号，初始密码通常为身份证后 6 位），不复用教务密码。 */
    val libraryUser: String = "",
    val libraryPassword: String = "",
    val campusUser: String = "",
    val campusPassword: String = "",
    val campusFingerprint: String = "",
) {
    /** 归一化后的电费楼栋体系（缺省或未知值均归为 `wanxiao`）。 */
    val normalizedElectricityProvider: String
        get() = normalizeElectricityProvider(electricityProvider)

    /** 当前是否选择 7–10 栋清远电控体系。 */
    val isQydkcz: Boolean
        get() = normalizedElectricityProvider == ELECTRICITY_PROVIDER_QYDKCZ

    /** 电费实际使用的学号，与 Go 侧 `Config.ElectricityCredentials()` 同一口径。 */
    val electricityAccount: String
        get() = if (electricityInheritEducation) studentId else electricityStudentId

    /** 电费实际使用的密码，关闭继承绝不回落教务密码（docs/contract.md §2 / §7.3）。 */
    val electricityEffectivePassword: String
        get() = if (electricityInheritEducation) eduPassword else electricityPassword

    /**
     * 当前电费配置是否完整：`wanxiao` 需学号；`qydkcz` 需学号 + 密码 + 微信电费凭证。
     *
     * 房间号不在此处硬卡：链接含 meterId 时可由 Go 层自动补全（UI 不解析链接，AGENTS A3）；
     * 若既无房间号链接又无 meterId，Go 查询会返回明确的 `3001` 提示。
     */
    val hasCompleteElectricityConfig: Boolean
        get() = if (isQydkcz) {
            electricityAccount.isNotBlank() &&
                electricityEffectivePassword.isNotBlank() &&
                electricityWechatId.isNotBlank()
        } else {
            electricityAccount.isNotBlank()
        }

    companion object {
        /** 学校代码内置默认值（学校事实，非个人隐私，docs/contract.md §2）。 */
        const val DEFAULT_CUSTOMER_CODE = "3126"

        /** 1–6 栋 / 11 栋（完美校园，默认）。 */
        const val ELECTRICITY_PROVIDER_WANXIAO = "wanxiao"

        /** 7–10 栋（清远电控，qydkcz.gdkm.edu.cn）。 */
        const val ELECTRICITY_PROVIDER_QYDKCZ = "qydkcz"

        fun normalizeElectricityProvider(raw: String?): String =
            if (raw?.trim()?.equals(ELECTRICITY_PROVIDER_QYDKCZ, ignoreCase = true) == true) {
                ELECTRICITY_PROVIDER_QYDKCZ
            } else {
                ELECTRICITY_PROVIDER_WANXIAO
            }
    }
}
