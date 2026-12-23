plugins {
    id(ThunderbirdPlugins.Library.jvm)
    alias(libs.plugins.android.lint)
}

codeCoverage {
    branchCoverage = 0
    lineCoverage = 0
}
