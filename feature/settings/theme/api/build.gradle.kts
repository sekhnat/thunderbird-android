plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.settings.theme.api"
}

dependencies {
    implementation(projects.core.ui.navigation)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
