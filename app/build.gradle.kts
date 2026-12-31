import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.firebase.perf) apply false
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val buddyQaLocal = providers.gradleProperty("buddyQaLocal").orElse("false").get().toBooleanStrict()
val useSupabase = providers.gradleProperty("useSupabase").orElse("true").get().toBooleanStrict()
val supabaseUrl = providers.gradleProperty("supabaseUrl").orElse("").get().trimEnd('/')
val supabasePublishableKey = providers.gradleProperty("supabasePublishableKey").orElse("").get()
/**
 * OAuth **Web** client ID — the value Supabase matches against the `aud` claim of the
 * Google ID token. It is a public identifier, not a secret, so it can live in BuildConfig.
 */
val googleWebClientId = providers.gradleProperty("googleWebClientId").orElse("").get()
val appVersionCode = providers.gradleProperty("appVersionCode").orElse("1").get().toIntOrNull()
    ?.takeIf { it in 1..2_100_000_000 }
    ?: error("appVersionCode must be an integer between 1 and 2100000000")
val appVersionName = providers.gradleProperty("appVersionName").orElse("1.0.0").get()
require(appVersionName.matches(Regex("[0-9]+(\\.[0-9]+)*")) && appVersionName.split('.').all { it.toIntOrNull() != null }) {
    "appVersionName must contain numeric version components within the Int range"
}
val webBaseUrl = if (buddyQaLocal) supabaseUrl else providers.gradleProperty("webBaseUrl")
    .orElse("https://uth-connect-web.vercel.app").get().trimEnd('/')
require(webBaseUrl.matches(Regex("https://[A-Za-z0-9.-]+(?::[0-9]+)?"))) {
    "Supply -PwebBaseUrl as a trusted HTTPS origin"
}
require(useSupabase) { "UTH Connect requires Supabase" }
if (useSupabase) {
    require(supabaseUrl.startsWith("https://") && supabasePublishableKey.startsWith("sb_publishable_")) {
        "Supply -PsupabaseUrl=https://... -PsupabasePublishableKey=sb_publishable_..."
    }
}
val googleServicesConfig = file("google-services.json")
if (buddyQaLocal) {
    val origin = URI(supabaseUrl)
    require(origin.scheme == "https" && origin.host == "10.0.2.2" && origin.port in 1024..65535 &&
        origin.rawPath.isEmpty() && origin.rawUserInfo == null && origin.rawQuery == null && origin.rawFragment == null) {
        "Buddy QA requires exact HTTPS emulator-local origin; no production fallback"
    }
    require(googleWebClientId.isBlank() && !googleServicesConfig.exists()) {
        "Buddy QA must run without production Google/Firebase configuration"
    }
    require(file("src/buddyQa/res/raw/buddy_qa_ca.pem").isFile) {
        "Generate the ephemeral runner CA before building Buddy QA"
    }
}
val allowMissingGoogleServices = providers.gradleProperty("allowMissingGoogleServices")
    .orElse("false").get().toBooleanStrict()
// CI markers take precedence over a developer's local R8/ProGuard opt-out.
val isCiBuild = providers.environmentVariable("CI").isPresent ||
    providers.environmentVariable("GITHUB_ACTIONS").isPresent
if (googleServicesConfig.isFile) {
    pluginManager.apply(libs.plugins.google.services.get().pluginId)
    pluginManager.apply(libs.plugins.firebase.crashlytics.get().pluginId)
    pluginManager.apply(libs.plugins.firebase.perf.get().pluginId)
} else {
    logger.warn("Firebase config is missing; debug builds will run without Google Services and Crashlytics.")
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    val requiredFirebaseConfig = googleServicesConfig
    val localOptOut = allowMissingGoogleServices && !isCiBuild
    doFirst {
        check(requiredFirebaseConfig.isFile || localOptOut) {
            "Release builds require app/google-services.json. Inject it from the GOOGLE_SERVICES_JSON secret before running Gradle. " +
                "Local R8/ProGuard checks may use -PallowMissingGoogleServices=true; this opt-out is ignored in CI."
        }
        if (!requiredFirebaseConfig.isFile) {
            logger.warn("Local Release opt-out: Firebase is disabled. This APK is for R8/ProGuard checks only, not distribution.")
        }
    }
}

android {
    namespace = "com.giathinh.uthconnect"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.giathinh.uthconnect"
        minSdk = 31
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("boolean", "USE_SUPABASE", useSupabase.toString())
        buildConfigField("String", "SUPABASE_URL", "\"${supabaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${supabasePublishableKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${googleWebClientId.replace("\\", "\\\\").replace("\"", "\\\"")}\"")

        buildConfigField("String", "WEB_BASE_URL", "\"$webBaseUrl\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (buddyQaLocal) {
        testBuildType = "buddyQa"
    }
    buildTypes {
        if (buddyQaLocal) {
            create("buddyQa") {
                initWith(getByName("debug"))
                isDebuggable = true
                applicationIdSuffix = ".buddyqa"
                matchingFallbacks += listOf("debug")
            }
        }
        release {
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        disable += "OldTargetRuntime"
    }
}

// Only the isolated QA app is buildable when the local QA endpoint is selected.
androidComponents {
    beforeVariants(selector().all()) { variant ->
        if (buddyQaLocal && variant.buildType != "buddyQa") variant.enable = false
    }
}

dependencies {
    if (buddyQaLocal) add("buddyQaImplementation", libs.androidx.compose.ui.test.manifest)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
    implementation(libs.youtube.player)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    // Exclude desktop JSR-223 bridge (rhino-engine); NewPipeExtractor runs Rhino directly in interpreted mode.
    implementation(libs.newpipe.extractor) {
        exclude(group = "org.mozilla", module = "rhino-engine")
    }
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.kyant.backdrop)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.zxing.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.collections.immutable)

    // Supabase Realtime SDK + Google Credential Manager.
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.realtime)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.credentials.core)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.googleid)

    // Máy quét QR điểm danh: preview + phân tích frame liên tục trong app.

    // Ghép trọ: bản đồ OpenStreetMap chấm pin khi đăng tin (không key/billing) + GPS vị trí hiện tại.
    implementation(libs.osmdroid.android)
    implementation(libs.play.services.location)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.perf)
    implementation(libs.firebase.config)
    implementation(libs.firebase.analytics)
    implementation(libs.kotlinx.coroutines.play.services)

    // DI
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    detektPlugins(libs.detekt.compose)
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    baseline = file("$rootDir/config/detekt/baseline.xml")
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**/*.kt")
        ktlint().editorConfigOverride(
            mapOf("ktlint_function_naming_ignore_when_annotated_with" to "Composable")
        )
    }
}

configurations.all {
    resolutionStrategy {
        force("androidx.concurrent:concurrent-futures:1.2.0")
    }
}

if (isCiBuild) {
    // Prefetch via Gradle so CI caches and retries the SDK jar instead of Robolectric's raw HttpURLConnection; update with robolectric / @Config(sdk).
    val robolectricSdkVersion = "12-robolectric-7732740-i7"
    val robolectricSdk = configurations.create("robolectricSdk") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }
    dependencies {
        add(robolectricSdk.name, "org.robolectric:android-all-instrumented:$robolectricSdkVersion")
    }
    val robolectricM2Dir = layout.buildDirectory.dir("robolectric-m2")
    val prepareRobolectricM2 = tasks.register<Sync>("prepareRobolectricM2") {
        from(robolectricSdk)
        into(robolectricM2Dir.map { it.dir("org/robolectric/android-all-instrumented/$robolectricSdkVersion") })
    }
    tasks.withType<Test>().configureEach {
        dependsOn(prepareRobolectricM2)
        systemProperty("maven.repo.local", robolectricM2Dir.get().asFile.absolutePath)
    }
}
