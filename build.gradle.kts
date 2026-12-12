// Top-level build file. Plugins are declared once here and applied per module.
// AGP 9 compiles Kotlin itself, so the org.jetbrains.kotlin.android plugin is not used.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}
