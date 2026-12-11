plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 工程目录含中文（D:\域启）：Gradle 会把测试 worker 的 classpath 写入 @argfile，
// 而 JDK 17 启动器按系统 ANSI（GBK）编码解析该文件，导致测试类加载失败（ClassNotFoundException）。
// 将构建输出放到纯 ASCII 路径即可规避，源码与构建行为不变。
// CI / 他人机器可用 -PasciiBuildDir=<绝对路径> 覆盖，避免依赖 Windows 盘符路径
val asciiBuildDir = (findProperty("asciiBuildDir") as String?)?.takeIf { it.isNotBlank() }
layout.buildDirectory.set(file(asciiBuildDir ?: "C:/yq-build/app"))

android {
    namespace = "com.yuqi.portal"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yuqi.portal"
        minSdk = 26
        targetSdk = 36
        versionCode = 35
        versionName = "1.5.6"
    }

    buildTypes {
        debug {
            // 1.1 起开启资源与代码压缩：APK 从 ~16MB 降到 ~7MB，启动也更快
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 用 debug 签名，使 release 包能直接覆盖安装到同一台机器上的 debug 版本，
            // 不必卸载（卸载会丢热点配置与已放行设备）。debuggable=false 才是流畅度的关键：
            // debug 包里 ART 基本不做 AOT 编译，界面首帧全靠解释执行。
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // 只依赖核心图标集；extended 会带入上万个图标，debug 包能多出 8MB+
    implementation("androidx.compose.material:material-icons-core")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

   // Shizuku：无 root 时以 shell 身份读取系统信息
    implementation(files("libs/shizuku-aidl-13.1.5.aar"))
    implementation(files("libs/shizuku-shared-13.1.5.aar"))
    implementation(files("libs/shizuku-api-13.1.5.aar"))
    implementation(files("libs/shizuku-provider-13.1.5.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}








