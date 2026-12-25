plugins {
    id(ThunderbirdPlugins.Library.androidCompose)
}

android {
    namespace = "net.thunderbird.feature.mail.messagefile.internal"
    resourcePrefix = "message_file_"
}

dependencies {
    implementation(projects.feature.mail.messageFile.api)

    implementation(projects.core.ui.contract)

    testImplementation(projects.core.ui.compose.testing)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
