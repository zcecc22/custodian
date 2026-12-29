plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.ksp)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// The release workflow passes -Pcustodian.versionName from the tag (v1.2.3 -> 1.2.3). versionCode is
// derived from it so it always increases with the version: major*1_000_000 + minor*1_000 + patch.
// Local builds without the property are 0.1.0-dev / 1, below every release.
val releaseVersionName: String? = project.findProperty("custodian.versionName") as String?
val releaseVersionCode: Int =
    releaseVersionName?.let { name ->
        val (major, minor, patch) =
            Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(name)?.destructured
                ?: throw GradleException(
                    "custodian.versionName must be MAJOR.MINOR.PATCH with each part 0-999, got '$name'"
                )
        (major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt()).also {
            if (it < 2) throw GradleException("custodian.versionName must be above 0.0.1, got '$name'")
        }
    } ?: 1

android {
    namespace = "com.kunzisoft.keepass"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    val gmsPackage = "com.google.android.gms"
    val credManagerPackage = "com.android.credentialmanager"

    defaultConfig {
        applicationId = "xyz.frentzel.custodian"
        minSdk = 31
        targetSdk = 37
        versionCode = releaseVersionCode
        versionName = releaseVersionName ?: "0.1.0-dev"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "GOOGLE_PLAY_SERVICES_PACKAGE", "\"$gmsPackage\"")
        buildConfigField("String", "CREDENTIAL_MANAGER_SERVICES_PACKAGE", "\"$credManagerPackage\"")
        buildConfigField("String[]", "ICON_PACKS", "{\"classic\",\"material\"}")

        manifestPlaceholders["googlePlayServicesPackage"] = gmsPackage
        manifestPlaceholders["credentialManagerPackage"] = credManagerPackage
    }

    buildFeatures {
        buildConfig = true
    }

    // A dependency list only Google can read: nobody else could check it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            // The same MIT licence file is in each Bouncy Castle jar
            pickFirsts.add("META-INF/LICENSE.md")
            pickFirsts.add("META-INF/versions/9/OSGI-INF/MANIFEST.MF")
        }
    }

    lint {
        warningsAsErrors = true
        baseline = file("lint-baseline.xml")
        // They change whenever upstream publishes
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }

    androidResources {
        // English only: leave out the translations inside the libraries
        localeFilters += "en"
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.media)
    // Lifecycle - ViewModel - Coroutines
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.google.material)
    // Token auto complete
    // From sources until https://github.com/splitwise/TokenAutoComplete/pull/422 fixed
    implementation(libs.tokenautocomplete)
    // Database
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    // Utilities
    implementation(libs.androidx.autofill)
    implementation(libs.joda.time)
    implementation(libs.chroma)
    implementation(libs.taptargetview)
    implementation(libs.commons.io)
    // Credentials
    implementation(libs.nbvcxz)
    implementation(libs.androidx.credentials)
    // Modules import
    implementation(project(":database"))
    implementation(project(":icon-pack"))
    // Tests
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
}
