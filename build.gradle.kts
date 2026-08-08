// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 Kotlin'i kendi classpath'ine koyuyor; sürümü burada bir kez
    // sabitlemezsek :shared modülü "plugin already on the classpath with an
    // unknown version" hatasıyla düşer (ADR-0006 ile eklenen JVM modülü).
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.aboutlibraries.android) apply false
}
