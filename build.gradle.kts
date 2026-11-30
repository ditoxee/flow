buildscript {
    dependencies {
        // AGP 9 компилирует Kotlin сам; версию компилятора фиксируем каталогом, как в QiYaa.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
