plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.messagefile.api"
}

dependencies {
    api(projects.feature.account.api)
    api(projects.feature.mail.folder.api)

    api(libs.tb.mobile.components.core.outcome)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
