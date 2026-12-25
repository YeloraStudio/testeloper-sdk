// Testeloper SDK. Pure Java with one runtime dependency, Google's Play in-app updates library (only asked whether an
// update is offered), so it fits any Android build: Java, Kotlin, Flutter, React Native, Unity, .NET MAUI, Cordova.
// Add it to the closed-test build only.
plugins {
    id("com.android.library")
    id("maven-publish")
}

// JitPack builds a Git tag and passes it as VERSION; the coordinates are com.github.YeloraStudio:testeloper-sdk:<tag>.
version = System.getenv("VERSION") ?: "0.5.0"

android {
    namespace = "com.yelora.testeloper.sdk"
    compileSdk = 36
    defaultConfig {
        // As low as the host apps go; features that need newer Android switch themselves off below their level.
        minSdk = 21
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("String", "SDK_VERSION", "\"${project.version}\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        // Java 8 language level: the widest compatibility with host build tool chains.
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    publishing { singleVariant("release") { withSourcesJar() } }
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = "com.github.YeloraStudio"
                artifactId = "testeloper-sdk"
                pom {
                    name.set("Testeloper SDK")
                    description.set("Measures closed-test usage for the Testeloper platform. Its only direct dependency is Google's Play in-app updates library.")
                    licenses { license { name.set("Apache-2.0"); url.set("https://www.apache.org/licenses/LICENSE-2.0") } }
                }
            }
        }
    }
}

dependencies {
    // The only one. Used under the Play Core SDK terms: https://developer.android.com/guide/playcore#license
    implementation("com.google.android.play:app-update:2.1.0")
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub in local unit tests.
    testImplementation("org.json:json:20240303")
}

// Java 8 bytecode on purpose (widest compatibility); the JDK only warns that the level is old.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-Xlint:-options") }
