# Contributing

Use JDK 21, Git and Maven 3.9.9. The checked-in script-only wrapper downloads Maven and verifies its distribution digest. From a checkout run `./mvnw -U -e clean verify` (Windows `.\mvnw.cmd -U -e clean verify`). Maven uses the normal local repository. Tycho resolves the Eclipse target on the first build.

Keep pure Java code under bundles/com.envsync.core and Eclipse adapters under bundles/com.envsync.eclipse. Feature and p2 metadata live under features and releng. Keep Spring dependencies optional. Add regression tests using synthetic data and distinguish automated, interactive and untested behavior in the PR. For launch changes, exercise Run, Debug and Relaunch after changing profiles and inspect saved configurations for leaked test values. For editing changes, verify cancellation and stale-file handling. Report the IDE and Java versions tested.

Use Python 3.11+ for the standard-library [release checks](docs/releasing.md). The disposable SDK test runner executes Jupiter tests separately from Maven.

Do not submit private .env files, generated outputs or secrets. Follow [Security](SECURITY.md) for sensitive reports. Contributions must be compatible with [EPL-2.0](LICENSE).
