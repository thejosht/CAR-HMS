# Test progress

The initial setup contains executable steps for all 11 contract files. The local run compiled and reached all 154 scenarios. Each scenario failed at its unfinished application command, rather than at a missing step or a fixture error.

The domain models, service interfaces and test stubs are in place. The application command bodies are still empty. Their implementation comes after this initial run.

## GitHub Actions

The **Domain contracts** workflow is triggered manually. It runs `./gradlew test --no-daemon`, stops after 15 minutes, and uploads the Cucumber and Gradle reports. Runs with failures are kept as part of the test history.

The initial run link will be added after it finishes. A passing run will be linked once all command implementations meet their contracts.
