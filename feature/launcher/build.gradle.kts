plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "app.k9mail.feature.launcher"
    resourcePrefix = "launcher_"
}

dependencies {
    api(projects.feature.changelog.api)
    implementation(projects.core.featureflag)
    implementation(projects.core.ui.navigation)
    implementation(projects.legacy.ui.base)

    implementation(projects.feature.onboarding.main)
    implementation(projects.feature.settings.import)
    implementation(projects.feature.settings.theme.api)

    implementation(projects.feature.account.api)
    implementation(projects.feature.account.edit)
    implementation(projects.feature.account.settings.api)
    implementation(projects.feature.account.setup)

    implementation(projects.feature.mail.addressList.api)
    implementation(projects.feature.mail.download.api)
    implementation(projects.feature.mail.message.list.api)
    implementation(projects.feature.mail.outlookExport.api)
    implementation(projects.feature.mail.outlookImport.api)
    implementation(projects.feature.search.index.api)
    implementation(projects.feature.debugSettings)

    implementation(libs.androidx.activity.compose)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
