plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.kunzisoft.keepass.icon"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":icon-pack:classic"))
    implementation(project(":icon-pack:material"))
}
