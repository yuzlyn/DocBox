plugins {
    id("com.diffplug.spotless") version "8.12.0"
    kotlin("jvm") version "2.2.10"
    application
}

group = "com.yuzlyn.docbox"

version = "0.1.0"

repositories { mavenCentral() }

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")

    // MySQL 访问
    implementation("com.mysql:mysql-connector-j:8.4.0")
    runtimeOnly("com.h2database:h2:2.5.252")
    implementation("com.zaxxer:HikariCP:5.1.0")

    // JSON（HTTP 层）
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.18.2")

    implementation("org.jsoup:jsoup:1.24.1")
    implementation("org.apache.commons:commons-csv:1.14.1")

    // 词典归档（与手机版同一组依赖）
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")

    // PDF 文本层（桌面版用上游 Apache PDFBox，替代 PDFBox-Android）
    implementation("org.apache.pdfbox:pdfbox:2.0.32")

    implementation("org.slf4j:slf4j-simple:2.0.16")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}

kotlin { jvmToolchain(21) }

application { mainClass.set("com.yuzlyn.docbox.desktop.MainKt") }

tasks.test {
    useJUnit()
    testLogging { events("passed", "skipped", "failed") }
}

spotless {
    lineEndings = com.diffplug.spotless.LineEnding.PRESERVE
    kotlin {
        target("src/**/*.kt")
        replaceRegex("Strip UTF-8 BOM", "^\uFEFF", "")
        ktfmt("0.58").googleStyle().configure {
            it.setBlockIndent(4)
            it.setContinuationIndent(4)
        }
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktfmt("0.58").kotlinlangStyle()
    }
}
