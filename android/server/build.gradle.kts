plugins { id("org.jetbrains.kotlin.jvm"); id("org.jetbrains.kotlin.plugin.serialization") }
kotlin { jvmToolchain(21) }
dependencies {
    implementation(project(":core"))
    testImplementation("junit:junit:4.13.2")
}
// one file that runs with nothing but Java
tasks.register<Jar>("serverJar") {
    archiveFileName = "coffee-server.jar"; manifest { attributes["Main-Class"] = "coffee.server.ServerKt" }
    from(sourceSets.main.get().output); val libs = configurations.runtimeClasspath; dependsOn(libs)
    from({ libs.get().map { zipTree(it) } }) { exclude("META-INF/versions/**", "META-INF/*.SF", "META-INF/*.RSA", "**/module-info.class") }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE; isPreserveFileTimestamps = false; isReproducibleFileOrder = true
}
tasks.named("assemble") { dependsOn("serverJar") }
