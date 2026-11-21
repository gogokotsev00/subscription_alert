package dev.subalert

import org.springframework.boot.fromApplication
import org.springframework.boot.with

/**
 * Local development entry point (`./gradlew bootTestRun`): starts the app against a throwaway PostgreSQL
 * container and enables the `dev` profile (see `src/test/resources/application-dev.yaml`).
 */
fun main(args: Array<String>) {
	fromApplication<BackendApplication>()
		.with(TestcontainersConfiguration::class)
		.withAdditionalProfiles("dev")
		.run(*args)
}
