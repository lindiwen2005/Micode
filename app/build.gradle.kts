plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "net.micode.notes"

    // 修改这里：匹配你下载的 SDK 30
    compileSdk = 30

    defaultConfig {
        applicationId = "net.micode.notes"
        minSdk = 30
        // 修改这里：匹配你下载的 SDK 30
        targetSdk = 30
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // === 这里是新增的代码，用来解决 Jar 包冲突报错 ===
    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/NOTICE.txt"
        }
    }
    // ==============================================
}

dependencies {
    // === 修改部分：使用兼容 SDK 30 的旧版本库 ===
    // 替换掉了原本的 libs.appcompat 等引用，改为写死的旧版本号
    implementation("androidx.appcompat:appcompat:1.3.1")
    implementation("com.google.android.material:material:1.4.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // 如果你需要 Activity 的新特性，也需要指定旧版本，否则默认会拉取最新的导致报错
    implementation("androidx.activity:activity:1.2.4")

    // === 保持不变：你的 Jar 包路径 ===
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))

    // === 测试库也建议指定旧版本，防止冲突 ===
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.3")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.4.0")
}