plugins { `java-library` }

dependencies {
    compileOnly(libs.android.lint.api)
}

tasks.compileJava {
    options.release.set(17)
    options.encoding = "UTF-8"
}
