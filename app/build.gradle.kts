import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.detekt)
}

val keystorePropertiesFile: File = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

fun hasSigningVars(): Boolean {
    return providers.environmentVariable("SIGNING_KEY_ALIAS").orNull != null
            && providers.environmentVariable("SIGNING_KEY_PASSWORD").orNull != null
            && providers.environmentVariable("SIGNING_STORE_FILE").orNull != null
            && providers.environmentVariable("SIGNING_STORE_PASSWORD").orNull != null
}

// Play-Fassung (Rosenweg/Website android-release.yml mit play_argumente -ProsenwegPlay=true, AAB):
// ohne Rosenweg Updater, Apps aus Google Play duerfen sich nicht selbst installieren. Siehe
// src/play/AndroidManifest.xml und docs/play-richtlinien.md.
val rosenwegPlay = findProperty("rosenwegPlay")?.toString() == "true"

base {
    val versionCode = project.property("VERSION_CODE").toString().toInt()
    archivesName = "anmeldung-$versionCode"
}

android {
    namespace = "ch.rosenweg4303.anmeldung"
    compileSdk {
        version = release(project.libs.versions.app.build.compileSDKVersion.get().toInt()) {
            minorApiLevel = project.libs.versions.app.build.compileSDKMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = project.property("APP_ID").toString()
        minSdk = project.libs.versions.app.build.minimumSDK.get().toInt()
        targetSdk = project.libs.versions.app.build.targetSDK.get().toInt()
        versionName = project.property("VERSION_NAME").toString()
        versionCode = project.property("VERSION_CODE").toString().toInt()
        buildConfigField("boolean", "ROSENWEG_PLAY", rosenwegPlay.toString())
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            register("release") {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        } else if (hasSigningVars()) {
            register("release") {
                keyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").get()
                storeFile = file(providers.environmentVariable("SIGNING_STORE_FILE").get())
                storePassword = providers.environmentVariable("SIGNING_STORE_PASSWORD").get()
            }
        } else {
            logger.warn("Warning: No signing config found. Build will be unsigned.")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // Anderes Paket: der Debug-Bau steht neben der echten App und hat eine andere Signatur,
            // bekommt von Rosenweg-Apps also nie etwas (gewollt)
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePropertiesFile.exists() || hasSigningVars()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    sourceSets {
        getByName("main").java.directories.add("src/main/kotlin")
        // UpdaterBruecke: APK ruft den Rosenweg Updater, Play-Fassung tut nichts
        // kotlin statt java: mit dem eingebauten Kotlin von AGP 9 uebersetzt Kotlin nur seine eigenen
        // Ordner (src/main/kotlin ist Standard), java.directories reicht fuer .kt nicht
        getByName("main").kotlin.directories.add(if (rosenwegPlay) "src/play/kotlin" else "src/apk/kotlin")
        if (rosenwegPlay) getByName("release").manifest.srcFile("src/play/AndroidManifest.xml")
        getByName("test").java.directories.add("src/test/kotlin")
    }

    compileOptions {
        val v = JavaVersion.valueOf(libs.versions.app.build.javaVersion.get())
        sourceCompatibility = v
        targetCompatibility = v
    }

    dependenciesInfo {
        includeInApk = false
    }

    tasks.withType<KotlinCompile> {
        compilerOptions.jvmTarget.set(JvmTarget.fromTarget(project.libs.versions.app.build.kotlinJVMTarget.get()))
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = true
        warningsAsErrors = false
        lintConfig = rootProject.file("lint.xml")
    }
}

detekt {
    baseline = file("detekt-baseline.xml")
    config.setFrom("$rootDir/detekt.yml")
    buildUponDefaultConfig = true
    allRules = false
}

// Play-Fassung: Modul ch.rosenweg4303:updater (kommt mit cloud) ganz weglassen; cloud ruft ihn seit
// 0.15.2 nur per Name auf
if (rosenwegPlay) {
    configurations.configureEach { exclude(group = "ch.rosenweg4303", module = "updater") }
}

dependencies {
    // Anmeldeschirm (Karte, Rosenweg-Konto, QR), Haupt-Sitzung im Keystore, Nextcloud-Zugang, Updater
    implementation(libs.rosenweg.cloud)
    implementation(libs.androidx.work)
    detektPlugins(libs.compose.detekt)

    testImplementation(libs.junit)
}

// detekt 1.23.x kennt als --jvm-target hoechstens 22 und laeuft nicht auf JDK 25 (CI: detekt-Job mit
// JDK 21). Betrifft nur die Analyse, nicht den erzeugten Bytecode (Java 25).
tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach { jvmTarget = "22" }
tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach { jvmTarget = "22" }
