import org.gradle.api.tasks.compile.JavaCompile

plugins {
    id("com.android.application")
}

val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
// Local builds (COTG) have no GITHUB_RUN_NUMBER. Keep a fallback that is
// never lower than the latest published version, otherwise a fresh local
// build misleadingly reports an old version in the About/log screen.
val appVersionCode = maxOf(ciRunNumber ?: 23, 23)
val appVersionName = "1.0.$appVersionCode"

android {
    namespace = "com.fz.print"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fz.print"
        minSdk = 24
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
    }

    signingConfigs {
        // A fixed debug key committed to the repo. CI and COTG both use it,
        // so a new build can be installed over the previous one without
        // uninstalling. This is a debug key, not a production release key.
        create("fixedDebug") {
            storeFile = rootProject.file("keystore/fz-debug.jks")
            storePassword = "fzprint"
            keyAlias = "fzdebug"
            keyPassword = "fzprint"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            // bcprov, bcpkix and bcutil each ship the same signed-JAR
            // metadata. It is not needed at runtime and would otherwise
            // collide while merging Java resources.
            excludes.addAll(listOf(
                "META-INF/BC1024KE.DSA",
                "META-INF/BC1024KE.SF",
                "META-INF/BC2048KE.DSA",
                "META-INF/BC2048KE.SF"
            ))
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixedDebug")
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10") {
        // PDFBox already brings the BouncyCastle provider; jcifs-ng would
        // otherwise add a second, newer copy with duplicate classes.
        exclude(group = "org.bouncycastle")
    }
    implementation("org.slf4j:slf4j-nop:1.7.36")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}
