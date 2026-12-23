plugins {
  id("uk.gov.justice.hmpps.gradle-spring-boot") version "11.1.6"
  kotlin("plugin.spring") version "2.5.0"
}

java {
  toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

configurations {
  testImplementation { exclude(group = "org.junit.vintage") }
}

val awsSdkVersion = "1.12.797"
extra["opentelemetry.version"] = "1.67.0"

dependencies {
  implementation("org.springframework.boot:spring-boot-starter-webflux")
  implementation("uk.gov.justice.service.hmpps:hmpps-kotlin-spring-boot-starter:3.1.0")
  implementation("uk.gov.justice.service.hmpps:hmpps-sqs-spring-boot-starter:7.7.0")

  implementation("com.amazonaws:aws-java-sdk-sts:$awsSdkVersion")
  implementation("software.amazon.sns:sns-extended-client:2.1.0")
  implementation("io.sentry:sentry-spring-boot-4-starter:8.69.0")

  implementation("com.jayway.jsonpath:json-path:3.0.0")

  // Open API Documentation (swagger)
  // Must implement springdoc-openapi-starter-webmvc-api to support Kotlin https://springdoc.org/#kotlin-support
  // Keep both Springdoc starters on 3.2.0 until Swagger Parser supports Swagger Core 3.x.
  implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.0")
  testImplementation("org.springdoc:springdoc-openapi-starter-webmvc-api:3.2.0")
  testImplementation("io.swagger.parser.v3:swagger-parser-v3:2.1.49") {
    exclude(group = "io.swagger.core.v3")
  }
  testImplementation("uk.gov.justice.service.hmpps:hmpps-kotlin-spring-boot-starter-test:3.1.0")

  constraints {
    testImplementation("org.objenesis:objenesis:3.6")
  }
}

tasks {

  test {
    useJUnitPlatform()
    testLogging.showExceptions = true
    testLogging.showStackTraces = true
    exclude("**/*IntTest*")

    val failedTests = mutableListOf<TestDescriptor>()
    val skippedTests = mutableListOf<TestDescriptor>()

    // See https://github.com/gradle/kotlin-dsl/issues/836
    addTestListener(object : TestListener {
      override fun beforeSuite(suite: TestDescriptor) {}
      override fun beforeTest(testDescriptor: TestDescriptor) {}
      override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {
        when (result.resultType) {
          TestResult.ResultType.FAILURE -> failedTests.add(testDescriptor)
          TestResult.ResultType.SKIPPED -> skippedTests.add(testDescriptor)
          else -> {}
        }
      }

      override fun afterSuite(suite: TestDescriptor, result: TestResult) {
        if (suite.parent == null) { // root suite
          logger.lifecycle("----")
          logger.lifecycle("Test result: ${result.resultType}")
          logger.lifecycle(
            "Test summary: ${result.testCount} tests, " +
              "${result.successfulTestCount} succeeded, " +
              "${result.failedTestCount} failed, " +
              "${result.skippedTestCount} skipped",
          )
          if (failedTests.isNotEmpty()) {
            logger.lifecycle("\tFailed Tests:")
            failedTests.forEach {
              parent?.let { parent ->
                logger.lifecycle("\t\t${parent.name} - ${it.name}")
              } ?: logger.lifecycle("\t\t${it.name}")
            }
          }

          if (skippedTests.isNotEmpty()) {
            logger.lifecycle("\tSkipped Tests:")
            skippedTests.forEach {
              parent?.let { parent ->
                logger.lifecycle("\t\t${parent.name} - ${it.name}")
              } ?: logger.lifecycle("\t\t${it.name}")
            }
          }
        }
      }
    })
  }
}

val test by testing.suites.existing(JvmTestSuite::class)

tasks.register<Test>("integrationTest") {
  description = "Runs the integration tests"
  group = "verification"
  testLogging.showExceptions = true
  testLogging.showStackTraces = true
  include("**/*IntTest*")
  testClassesDirs = files(test.map { it.sources.output.classesDirs })
  classpath = files(test.map { it.sources.runtimeClasspath })
  dependsOn(test)
}

tasks.register<Copy>("installGitHooks") {
  from(layout.projectDirectory.dir("hooks"))
  into(layout.projectDirectory.dir(".git/hooks"))
}
