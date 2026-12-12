import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin data: sounds, and later patterns and projects. No Android code.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Every module gets its own group so same-named modules never clash.
group = "com.shrinkkk.pocketpunch.model"

dependencies {
    testImplementation(libs.junit)
}
