plugins {
    `java-library`
    `maven-publish`
}

group = "club.tesseract"
// The release workflow takes the version from the tag.
version = System.getenv("TAG_VERSION") ?: "0.2.0-beta"

repositories {
    mavenCentral()
}

dependencies {

    api(libs.minestom)
    api(libs.minestom.polar)
    // fastutil is needed at compile time for polar's API but minestom only provides it at runtime
    compileOnly("it.unimi.dsi:fastutil:8.5.18")

    compileOnly(libs.slf4j.api)

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testImplementation("org.mockito:mockito-junit-jupiter:5.14.2")
    testImplementation(libs.slf4j.api)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly(libs.logback)
}

java {
    withSourcesJar()
    withJavadocJar()

    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    test {
        useJUnitPlatform()
        workingDir = file("run")
        // Byte Buddy experimental mode for Java 25+ support
        jvmArgs("-Dnet.bytebuddy.experimental=true")
        doFirst {
            workingDir.mkdirs()
        }
    }

    compileJava {
        options.encoding = "UTF-8"
    }

    register<JavaExec>("runTestServer") {
        group = "application"
        mainClass = "club.tesseract.polar.TestMinestomServer"
        classpath = sourceSets["test"].runtimeClasspath
        workingDir = file("run")
        standardInput = System.`in`
    }
}

publishing {
    repositories {
        maven {
            name = "release"
            url = uri("https://repo.tesseract.club/releases")
            credentials {
                username = System.getenv("MAVEN_USERNAME")
                password = System.getenv("MAVEN_SECRET")
            }
        }
    }

    publications.create<MavenPublication>("polaris") {
        from(components["java"])

        pom {
            name = "Polaris"
            description = "A multi-region Polar world loader for Minestom"
            url = "https://github.com/TropicalShadow/polaris"
            licenses {
                license {
                    name = "MIT"
                    url = "https://opensource.org/licenses/MIT"
                }
            }
            scm {
                url = "https://github.com/TropicalShadow/polaris"
            }
        }
    }
}
