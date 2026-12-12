plugins {
    `kotlin-dsl`
}

dependencies {
    // Versions are fixed here and nowhere else (see BtVersions.kt for the library coordinates).
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    implementation("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0")
    implementation("org.jetbrains.compose:compose-gradle-plugin:1.13.0")
    // boxtheta.publish: Dokka writes the API docs for the -javadoc jar; vanniktech's maven-publish plugin makes the
    // publication (sources and javadoc jars, POM, signing) and uploads to Maven Central through the Central Portal.
    implementation("org.jetbrains.dokka:dokka-gradle-plugin:2.3.1")
    implementation("com.vanniktech:gradle-maven-publish-plugin:0.37.0")
}
