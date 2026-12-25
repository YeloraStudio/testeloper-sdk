import java.util.Properties

// A plain app with the SDK, standing in for a developer's app under test. Java like the SDK: nothing else to set up.
// Local settings (not in git) go in local.properties or ~/.gradle/gradle.properties:
//   testeloperApiUrl=http://192.168.1.20:5280   an API on your network (default: the live API)
//   testeloperDetailedStats=true                also record pages and named buttons (default: false)
// Release signing: .local/demo-signing.properties (storeFile, storePassword, keyAlias, keyPassword).
plugins {
    id("com.android.application")
}

val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
fun setting(name: String): String? = (providers.gradleProperty(name).orNull ?: local.getProperty(name))?.takeIf { it.isNotBlank() }
val signing: Properties? = rootProject.file(".local/demo-signing.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use(::load) } }

android {
    namespace = "com.yelora.testeloper.demo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yelora.testeloper.demo"
        // The SDK itself goes down to 21; the demo uses adaptive icons, so 26.
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.5.0"
        manifestPlaceholders["testeloperApiUrl"] = setting("testeloperApiUrl") ?: ""
        manifestPlaceholders["testeloperDetailedStats"] = setting("testeloperDetailedStats") ?: "false"
    }

    signingConfigs {
        signing?.let { p ->
            create("release") {
                storeFile = rootProject.file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Without the signing file the release build fails rather than quietly signing with the debug key.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation(project(":sdk"))
}

// Java 8 bytecode on purpose (widest compatibility); the JDK only warns that the level is old.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-Xlint:-options") }
