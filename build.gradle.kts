// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    base
    alias(libs.plugins.spotless)
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

spotless {
    lineEndings = com.diffplug.spotless.LineEnding.PRESERVE
    kotlin {
        target("app/src/**/*.kt", "lint-checks/src/**/*.kt")
        replaceRegex("Strip UTF-8 BOM", "^\uFEFF", "")
        ktfmt("0.58").googleStyle().configure {
            it.setBlockIndent(4)
            it.setContinuationIndent(4)
        }
    }
    java {
        target("app/src/**/*.java", "lint-checks/src/**/*.java")
        googleJavaFormat("1.28.0")
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts", "lint-checks/*.gradle.kts")
        ktfmt("0.58").kotlinlangStyle()
    }
}
