package org.boxtheta.build

/** Library coordinates shared by every module (the plugin versions live in build-logic/build.gradle.kts). */
object BtVersions {
    const val COMPOSE = "1.13.0"
    const val COROUTINES = "1.10.2"
    const val JUNIT4 = "4.13.2"
    const val JDK = 25

    const val composeRuntime = "org.jetbrains.compose.runtime:runtime:$COMPOSE"
    const val composeFoundation = "org.jetbrains.compose.foundation:foundation:$COMPOSE"
    const val composeUi = "org.jetbrains.compose.ui:ui:$COMPOSE"
    const val composeUiTestJunit4 = "org.jetbrains.compose.ui:ui-test-junit4:$COMPOSE"
    const val coroutinesSwing = "org.jetbrains.kotlinx:kotlinx-coroutines-swing:$COROUTINES"
    const val junit4 = "junit:junit:$JUNIT4"

    /** JediTerm (terminal module only), from JetBrains' IntelliJ dependencies repository (see settings.gradle.kts). */
    const val JEDITERM = "3.76"
    const val jeditermCore = "org.jetbrains.jediterm:jediterm-core:$JEDITERM"
    const val jeditermUi = "org.jetbrains.jediterm:jediterm-ui:$JEDITERM"

    /**
     * JetBrains' `org.jetbrains.androidx.*` forks that Compose 1.13 still requests, mapped to the Google artefact
     * each one only redirects to (their desktop jars are empty). The versions are those the rest of the graph
     * already resolves, so substituting removes three jars and changes no classes.
     */
    val androidxRedirects: Map<String, String> = mapOf(
        "org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose" to "androidx.lifecycle:lifecycle-runtime-compose:2.11.0",
        "org.jetbrains.androidx.savedstate:savedstate-compose" to "androidx.savedstate:savedstate-compose:1.5.0",
        "org.jetbrains.androidx.navigationevent:navigationevent-compose" to "androidx.navigationevent:navigationevent-compose:1.1.1",
    )
}
