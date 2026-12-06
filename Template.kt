package com.example.apkhub

/** قالب مشروع Android بسيط يُنشأ عند إضافة مشروع جديد. */
object Template {
    fun files(name: String, pkg: String): Map<String, String> {
        val pkgPath = pkg.replace('.', '/')
        fun fill(s: String) = s.replace("__PKG__", pkg).replace("__NAME__", name)
        return mapOf(
            "settings.gradle.kts" to fill(SETTINGS),
            "build.gradle.kts" to fill(ROOT_BUILD),
            "gradle.properties" to fill(PROPS),
            "gradle/wrapper/gradle-wrapper.properties" to fill(WRAPPER),
            "app/build.gradle.kts" to fill(APP_BUILD),
            "app/src/main/AndroidManifest.xml" to fill(MANIFEST),
            "app/src/main/java/$pkgPath/MainActivity.kt" to fill(MAIN_ACTIVITY),
            ".github/workflows/build.yml" to fill(WORKFLOW)
        )
    }

    private val SETTINGS = """
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "__NAME__"
include(":app")
""".trimStart()

    private val ROOT_BUILD = """
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
}
""".trimStart()

    private val PROPS = """
org.gradle.jvmargs=-Xmx2048m
android.useAndroidX=true
""".trimStart()

    private val WRAPPER = """
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-8.9-bin.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
""".trimStart()

    private val APP_BUILD = """
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "__PKG__"
    compileSdk = 34

    defaultConfig {
        applicationId = "__PKG__"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
""".trimStart()

    private val MANIFEST = """
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application android:label="__NAME__">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""".trimStart()

    private val MAIN_ACTIVITY = """
package __PKG__

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Hello from __NAME__"
            textSize = 24f
            setPadding(48, 48, 48, 48)
        })
    }
}
""".trimStart()

    private val WORKFLOW = """
name: Build APK

on:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: 8.9
      - run: gradle assembleDebug --no-daemon
      - uses: actions/upload-artifact@v4
        with:
          name: app-debug
          path: app/build/outputs/apk/debug/*.apk
          if-no-files-found: error
""".trimStart()
}
