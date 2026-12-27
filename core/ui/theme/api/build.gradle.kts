plugins {
    id(ThunderbirdPlugins.Library.kmpCompose)
}

kotlin {
    android {
        namespace = "net.thunderbird.core.ui.theme.api"
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            api(projects.core.preference.api)
        }
    }
}

codeCoverage {
    lineCoverage = 0
}
