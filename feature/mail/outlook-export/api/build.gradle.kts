plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.outlookexport.api"
}

dependencies {
    api(projects.feature.account.api)
    api(projects.feature.mail.folder.api)

    implementation(projects.core.ui.navigation)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
