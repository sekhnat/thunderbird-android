plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.search.index.api"
}

dependencies {
    api(projects.feature.account.api)

    implementation(projects.core.ui.navigation)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
