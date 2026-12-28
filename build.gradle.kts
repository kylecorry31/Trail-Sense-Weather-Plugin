plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
}

tasks.register("clean") {
    delete(rootProject.layout.buildDirectory)
}
