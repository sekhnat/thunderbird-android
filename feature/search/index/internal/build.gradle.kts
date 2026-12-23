plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.search.index.internal"
    resourcePrefix = "search_index_"
}

dependencies {
    implementation(projects.feature.search.index.api)

    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.navigation)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
