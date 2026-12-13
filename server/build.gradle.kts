plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
}

// Keep every library the server ships under Apache-2.0, MIT or BSD terms:
// Log4j2 replaces Logback (EPL-2.0 or LGPL-2.1), and Tomcat's own Jakarta
// Annotations classes replace the EPL-2.0 jar.
configurations.all {
    exclude(group = "org.springframework.boot", module = "spring-boot-starter-logging")
    exclude(group = "jakarta.annotation", module = "jakarta.annotation-api")
}

dependencies {
    implementation(project(":sdk-java"))
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-log4j2")
    implementation("org.apache.tomcat:tomcat-annotations-api")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    from(rootProject.file("script/src/cues.js")) {
        into("static")
    }
    from(rootProject.file("llms.txt")) {
        into("static/support")
    }
}

tasks.bootJar {
    archiveFileName = "cues.jar"
}

tasks.jar {
    enabled = false
}
