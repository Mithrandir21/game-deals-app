plugins {
    alias(libs.plugins.gamedeals.kmp.feature)
    alias(libs.plugins.mokkery)
}

kotlin {
    sourceSets {
        val androidDeviceTest by getting {
            dependencies {
                implementation(libs.androidx.espresso.device)
            }
        }
    }
}

