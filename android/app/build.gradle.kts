import java.util.Properties
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        moduleName = "echo"
        browser {
            val projectDirPath = project.projectDir.path
            commonWebpackConfig {
                outputFileName = "echo.js"
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply {
                    static = (static ?: mutableListOf()).apply {
                        add(projectDirPath)
                    }
                }
            }
        }
        binaries.executable()
    }

    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    val xcf = XCFramework("GrapheneKit")
    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "GrapheneKit"
            isStatic = true
            xcf.add(this)
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(compose.materialIconsExtended)
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.media3:media3-exoplayer:1.5.0")
            implementation("androidx.media3:media3-session:1.5.0")
            implementation("androidx.media3:media3-common:1.5.0")
            implementation("androidx.media3:media3-ui:1.5.0")
            implementation("androidx.room:room-runtime:2.6.1")
            implementation("androidx.room:room-ktx:2.6.1")
            implementation("androidx.work:work-runtime-ktx:2.10.0")
            implementation("androidx.documentfile:documentfile:1.0.1")
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
            implementation("com.squareup.retrofit2:retrofit:2.11.0")
            implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.0")
        }
        androidUnitTest.dependencies {
            implementation("junit:junit:4.13.2")
        }
        wasmJsMain.dependencies {
        }
        iosMain.dependencies {
        }
    }
}

android {
    namespace = "com.echo.musicplayer"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.echo.musicplayer"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        val localPropsFile = rootProject.file("local.properties")
        val localPropMap = if (localPropsFile.exists()) {
            localPropsFile.readLines()
                .mapNotNull { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#") || !trimmed.contains("=")) null
                    else trimmed.substringBefore("=").trim() to trimmed.substringAfter("=").trim().removeSurrounding("\"")
                }
                .toMap()
        } else {
            emptyMap()
        }
        fun resolveConfigSecret(key: String): String =
            localPropMap[key]?.takeIf { it.isNotEmpty() }
                ?: (project.findProperty(key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: System.getenv(key)?.trim()?.takeIf { it.isNotEmpty() }
                ?: ""

        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"${resolveConfigSecret("JAMENDO_CLIENT_ID")}\"")
        buildConfigField("String", "WAA_API_KEY", "\"${resolveConfigSecret("WAA_API_KEY")}\"")
        buildConfigField("String", "WAA_REQUEST_KEY", "\"${resolveConfigSecret("WAA_REQUEST_KEY")}\"")
        buildConfigField("String", "STREAM_RESOLVER_BASE_URL", "\"${resolveConfigSecret("STREAM_RESOLVER_BASE_URL")}\"")
        buildConfigField("boolean", "ENABLE_PROVIDER_DIAGNOSTICS", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += listOf("edition", "audience")
    productFlavors {
        create("music") {
            dimension = "edition"
            resValue("string", "app_name", "Graphene Music")
        }
        create("zero") {
            dimension = "edition"
            applicationIdSuffix = ".zero"
            resValue("string", "app_name", "Graphene Zero")
        }
        create("dev") {
            dimension = "audience"
            buildConfigField("boolean", "ENABLE_PROVIDER_DIAGNOSTICS", "true")
        }
        create("public") {
            dimension = "audience"
            buildConfigField("boolean", "ENABLE_PROVIDER_DIAGNOSTICS", "false")
        }
    }

    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropsFile.exists()) {
            keystorePropsFile.inputStream().use(::load)
        }
    }
    val releaseStoreFilePath = keystoreProps.getProperty("storeFile")?.trim().orEmpty()
    val releaseStorePassword = keystoreProps.getProperty("storePassword")?.trim().orEmpty()
    val releaseKeyAlias = keystoreProps.getProperty("keyAlias")?.trim().orEmpty()
    val releaseKeyPassword = keystoreProps.getProperty("keyPassword")?.trim().orEmpty()
    val hasReleaseSigning = keystorePropsFile.exists() &&
        releaseStoreFilePath.isNotEmpty() &&
        releaseStorePassword.isNotEmpty() &&
        releaseKeyAlias.isNotEmpty() &&
        releaseKeyPassword.isNotEmpty() &&
        rootProject.file(releaseStoreFilePath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFilePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    add("kspAndroid", "androidx.room:room-compiler:2.6.1")
}
