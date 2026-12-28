import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun segredo(nome: String): String? = providers.environmentVariable(nome).orNull?.takeIf { it.isNotBlank() }

// A chave de assinatura fica fora do repositório. Sem ela, o APK sai com a chave de testes
// da máquina: instala, mas não atualiza por cima do app publicado.
val chaveDeAssinatura = segredo("CHAVE_ARQUIVO")

android {
    namespace = "app.taquanto"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.taquanto"
        minSdk = 26
        targetSdk = 36
        versionCode = segredo("VERSAO_CODIGO")?.toInt() ?: 1
        versionName = "1.0.$versionCode"
        // O leitor de texto pesa uns 11 MB por tipo de processador; celular usa só estes.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        if (chaveDeAssinatura != null) {
            create("release") {
                storeFile = file(chaveDeAssinatura)
                storePassword = segredo("CHAVE_SENHA")
                keyAlias = segredo("CHAVE_NOME")
                keyPassword = segredo("CHAVE_SENHA")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (chaveDeAssinatura != null) "release" else "debug")
            isMinifyEnabled = false
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.navigation)
    implementation(libs.androidx.work)
    implementation(libs.kotlinx.serialization)
    implementation(libs.mlkit.texto)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
}
