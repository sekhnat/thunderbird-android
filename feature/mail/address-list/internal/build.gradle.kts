plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.addresslist.internal"
    resourcePrefix = "address_list_"
}

dependencies {
    implementation(projects.feature.mail.addressList.api)

    implementation(projects.core.android.common)
    implementation(projects.core.file)
    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.navigation)

    implementation(libs.kotlinx.io.core)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
