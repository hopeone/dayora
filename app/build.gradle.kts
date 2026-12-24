import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Vocora와 같은 방식으로 Git에서 제외한 로컬 파일에서 릴리스 서명 정보를 읽는다.
val releaseSigningProperties = providers.fileContents(
    rootProject.layout.projectDirectory.file("keystore.properties")
).asText.orNull?.let { contents ->
    Properties().apply { load(contents.reader()) }
}

android {
    namespace = "com.hopeone.myjournal"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.hopeone.myjournal"
        minSdk = 26
        targetSdk = 37
        // 배포할 때는 설치된 앱보다 큰 값으로 올린다. 기존 로컬 릴리스 APK는 2였다.
        versionCode = 7
        versionName = "1.7"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 비밀번호를 입력하기 전에도 Gradle 동기화와 미서명 빌드를 실행할 수 있다.
    val localReleaseSigning = releaseSigningProperties?.let { properties ->
        val storePath = properties.getProperty("storeFile")
        val alias = properties.getProperty("keyAlias")
        val storeSecret = properties.getProperty("storePassword")
        val keySecret = properties.getProperty("keyPassword")
        if (storePath.isNullOrBlank() || alias.isNullOrBlank() ||
            storeSecret.isNullOrBlank() || keySecret.isNullOrBlank()
        ) {
            null
        } else {
            signingConfigs.create("release") {
                storeFile = rootProject.file(storePath)
                storePassword = storeSecret
                keyAlias = alias
                keyPassword = keySecret
            }
        }
    }

    buildTypes {
        debug {
            // 일반 개발용과 기존 격리 테스트용 모두 실사용 앱과 데이터를 분리한다.
            applicationIdSuffix = ".debug"
            if (providers.gradleProperty("dayoraIsolatedTest").orNull == "true") {
                applicationIdSuffix = ".uitest"
            }
        }
        release {
            signingConfig = localReleaseSigning
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

// 서명된 릴리스 APK만 GitHub에 올릴 이름으로 복사한다.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        tasks.register<Sync>("prepareReleaseApk") {
            from(variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK)) {
                include("*.apk")
                exclude("*-unsigned.apk")
                rename { "dayora.apk" }
            }
            into(layout.buildDirectory.dir("outputs/distribution"))
        }
    }
}

ksp {
    // 향후 데이터베이스 마이그레이션에서 비교할 스키마를 보관한다.
    arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.absolutePath)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity)
    implementation(libs.google.play.services.auth)
    implementation(libs.kotlinx.coroutines.play.services)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
