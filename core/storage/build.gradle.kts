import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin: saving and loading the project. No Android code.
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
group = "com.shrinkkk.pocketpunch.storage"

dependencies {
    api(project(":core:device"))

    testImplementation(libs.junit)
}
