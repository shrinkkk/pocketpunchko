import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin: the device's behaviour and what its screen shows, with no Android code.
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

// Distinct group: :core:device and :ui:device share the name "device".
group = "com.shrinkkk.pocketpunch.core"

dependencies {
    api(project(":core:model"))

    testImplementation(libs.junit)
}
