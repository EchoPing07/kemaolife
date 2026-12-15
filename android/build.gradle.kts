// 顶层构建脚本：只声明插件版本，具体配置在各模块。
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
