plugins { java }

group = "cn.craftismine"
version = "0.2.0"

java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))
repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://libraries.minecraft.net/")
}
dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")
    compileOnly("org.yaml:snakeyaml:2.2")
    compileOnly("com.mojang:brigadier:1.3.11")
}

configurations.testImplementation { extendsFrom(configurations.compileOnly.get()) }

val regression by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("cn.craftismine.paper.Regression")
    enableAssertions = true
}
tasks.check { dependsOn(regression) }
// The JUnit-free regression suite runs through the `regression` task above, not Gradle's test discovery.
tasks.test { failOnNoDiscoveredTests = false }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
tasks.jar { archiveFileName.set("CraftisMine.jar") }
