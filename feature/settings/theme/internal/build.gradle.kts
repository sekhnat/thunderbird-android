plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.settings.theme.internal"
    resourcePrefix = "theme_settings_"
}

dependencies {
    implementation(projects.feature.settings.theme.api)

    implementation(projects.core.preference.api)
    implementation(projects.core.ui.contract)
    implementation(projects.core.ui.navigation)
    implementation(projects.core.ui.theme.api)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
