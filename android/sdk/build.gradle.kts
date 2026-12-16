// Testeloper SDK. Pure Java with no runtime dependencies (not even the Kotlin standard library), so it fits any
// Android build: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI, Cordova. Add it to the closed-test build only.
plugins {
    id("com.android.library")
}

android {
    namespace = "com.yelora.testeloper.sdk"
    compileSdk = 36
    defaultConfig {
        // As low as the host apps go; features that need newer Android switch themselves off below their level.
        minSdk = 21
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "SDK_VERSION", "\"0.1.0\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        // Java 8 language level: the widest compatibility with host build tool chains.
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub in local unit tests.
    testImplementation("org.json:json:20240303")
}

// Java 8 bytecode on purpose (widest compatibility); the JDK only warns that the level is old.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-Xlint:-options") }
