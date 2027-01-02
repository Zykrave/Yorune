import com.android.build.api.artifact.ArtifactTransformationRequest
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.FilterConfiguration
import com.android.build.api.variant.VariantOutputConfiguration
import java.io.File
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.zykrave.yorune"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.zykrave.yorune"
    minSdk = 29
    targetSdk = 36
    versionCode = 10
    versionName = "1.4.7"

    buildConfigField("String", "GITHUB_OWNER", "\"Zykrave\"")
    buildConfigField("String", "GITHUB_REPO", "\"Yorune\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a", "armeabi-v7a")
      isUniversalApk = true
    }
  }

  // Release signing: reads keystore.properties (project root) if present,
  // otherwise falls back to environment variables (useful for CI).
  val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
  }
  fun signingValue(propKey: String, envKey: String): String? =
    keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
      ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

  val releaseStoreFile = signingValue("storeFile", "KEYSTORE_PATH")?.let { rootProject.file(it) }
  val hasReleaseSigning = releaseStoreFile?.exists() == true

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = releaseStoreFile
        storePassword = signingValue("storePassword", "STORE_PASSWORD")
        keyAlias = signingValue("keyAlias", "KEY_ALIAS")
        keyPassword = signingValue("keyPassword", "KEY_PASSWORD")
      }
    }
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".debug"
    }
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    dex {
      useLegacyPackaging = true
    }
    jniLibs {
      excludes += listOf("lib/x86/**", "lib/x86_64/**")
    }
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.documentfile)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.palette.ktx)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  implementation(libs.coil.video)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.libvlc.all)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

abstract class RenameApkFilesTask : DefaultTask() {
  @get:InputFiles abstract val apkFolder: DirectoryProperty

  @get:OutputDirectory abstract val outFolder: DirectoryProperty

  @get:Input abstract val versionName: Property<String>

  @get:Input abstract val buildTypeSuffix: Property<String>

  @get:Internal
  abstract val transformationRequest: Property<ArtifactTransformationRequest<RenameApkFilesTask>>

  @TaskAction
  fun taskAction() {
    val targetDir = outFolder.get().asFile
    if (targetDir.isDirectory) {
      targetDir.listFiles { file ->
        file.isFile && file.extension.equals("apk", ignoreCase = true)
      }?.forEach { it.delete() }
    }
    transformationRequest.get().submit(this) { builtArtifact ->
      val abi =
        builtArtifact.filters
          .firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }
          ?.identifier
      val qualifier =
        abi
          ?: if (builtArtifact.outputType == VariantOutputConfiguration.OutputType.UNIVERSAL) {
            "universal"
          } else {
            null
          }
      val parts = buildList {
        add("Yorune-v${versionName.get()}")
        if (qualifier != null) add(qualifier)
        val suffix = buildTypeSuffix.get()
        if (suffix.isNotEmpty()) add(suffix)
      }
      val outputFile = outFolder.get().file("${parts.joinToString("-")}.apk").asFile
      outputFile.parentFile?.mkdirs()
      File(builtArtifact.outputFile).copyTo(outputFile, overwrite = true)
      outputFile
    }
  }
}

androidComponents {
  val appVersionName = android.defaultConfig.versionName ?: "0.0.0"
  onVariants { variant ->
    val suffix = if (variant.buildType == "release") "" else variant.buildType.orEmpty()
    val renameTask =
      tasks.register(
        "rename${variant.name.replaceFirstChar { it.uppercaseChar() }}Apks",
        RenameApkFilesTask::class.java
      ) {
        versionName.set(appVersionName)
        buildTypeSuffix.set(suffix)
      }
    val transformationRequest =
      variant.artifacts
        .use(renameTask)
        .wiredWithDirectories(RenameApkFilesTask::apkFolder, RenameApkFilesTask::outFolder)
        .toTransformMany(SingleArtifact.APK)
    renameTask.configure { this.transformationRequest.set(transformationRequest) }
  }
}
