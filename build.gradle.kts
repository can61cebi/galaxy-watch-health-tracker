// build.gradle.kts (root level)
plugins {
    id("com.android.application") version "8.5.0" apply false
    id("com.android.library") version "8.5.0" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
    id("com.google.devtools.ksp") version "1.9.22-1.0.17" apply false
    id("androidx.room") version "2.6.1" apply false
}

buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:8.5.0")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.22")
    }
}

tasks.register("clean", Delete::class) {
    delete(rootProject.buildDir)
}

// Deep clean task - Room database cache sorunlarını çözer
tasks.register("deepClean") {
    group = "build"
    description = "Deep clean including build directories, caches, and generated files"

    doLast {
        delete(rootProject.buildDir)

        // Her modül için build ve .cxx klasörlerini sil
        subprojects.forEach { project ->
            delete(project.buildDir)
            delete("${project.projectDir}/.cxx")
            delete("${project.projectDir}/build")
        }

        println("Deep clean completed! Now run: ./gradlew build")
    }
}

// Room için temizlik ve rebuild
tasks.register("cleanRoomBuild") {
    group = "build"
    description = "Clean and rebuild with Room database regeneration"

    doLast {
        delete(rootProject.buildDir)

        subprojects.forEach { project ->
            delete("${project.buildDir}/generated/ksp")
            delete("${project.buildDir}/tmp/kapt3")
        }

        println("Room build cleaned! Run: ./gradlew :mobile:assembleDebug")
    }
}

// Version constants
ext {
    extra["compileSdk"] = 34
    extra["minSdk"] = 29
    extra["targetSdk"] = 34
    extra["versionCode"] = 1
    extra["versionName"] = "1.0.0"
}
