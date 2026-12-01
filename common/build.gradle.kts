plugins {
    alias(libs.plugins.gamedeals.kmp.library)
    alias(libs.plugins.kotlinx.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx)
            api(libs.kotlinx.properties)
            api(libs.kotlinx.datetime)
            implementation(libs.coroutines)
            implementation(libs.koin.core)

            implementation(project(":logging"))
        }

        androidMain.dependencies {
            implementation(libs.androidx.ktx)
            implementation(libs.androidx.appcompat)
            implementation(libs.material)

            implementation(libs.koin.android)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.testing)
        }

        val androidHostTest by getting {
            dependencies {
                implementation(libs.junit)
                implementation(libs.mockk)
                implementation(libs.coroutines.testing)
            }
        }

        // The encrypted store needs the real Android Keystore, so its tests run on a device. The library convention
        // plugin turns device tests on once `src/androidDeviceTest/` exists but leaves the dependencies to the module.
        val androidDeviceTest by getting {
            dependencies {
                implementation(libs.androidx.junit)
                implementation(libs.androidx.runner)
            }
        }
    }
}

