plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.outlookimport.internal"
    resourcePrefix = "outlook_import_"
}

dependencies {
    implementation(projects.feature.mail.outlookImport.api)

    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.navigation)

    implementation(libs.kotlinx.serialization.json)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
