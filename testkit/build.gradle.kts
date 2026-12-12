plugins {
    id("boxtheta.module")
}

dependencies {
    api(project(":components"))
    api(org.boxtheta.build.BtVersions.composeUiTestJunit4)
}
