plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.addresslist.internal"
    resourcePrefix = "address_list_"
}

dependencies {
    implementation(projects.feature.mail.addressList.api)

    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.navigation)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
