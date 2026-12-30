# What the tests call must stay in the app as it is. Never used for a release: see app/build.gradle.kts.
-keep class xyz.frentzel.custodian.** { *; }
-keep class kotlin.** { *; }
-keep class androidx.core.os.** { *; }
-keep class androidx.test.** { *; }
-keep class androidx.tracing.** { *; }
-keep class androidx.concurrent.** { *; }
-keep class com.google.common.util.concurrent.** { *; }
