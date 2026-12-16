![EnvSync — Pick a profile. Run your project.](docs/branding/banner.svg)

Manage `.env` files and switch launch profiles in Eclipse and Spring Tool Suite. Select a profile from the toolbar, trace values to their source in Environment Manager, or pin a profile to one launch. EnvSync reads saved project files each time you run or debug.

**1.0.0 is in preparation.** No public update site, release or Marketplace listing is announced. The target is Java 21 and Eclipse 2024-09 or later with JDT. Spring Tools is optional. Spring Boot and Dashboard runtime checks for this candidate are pending.

**Unsigned plug-in.** Eclipse or STS may ask you to approve unsigned components. Review the [installation and trust guide](docs/installation.md#review-trust-prompts) before proceeding.

## See where a value comes from

With **dev** selected, `.env.dev` supplies the host for the URL defined in `.env`. Environment Manager shows which definitions won and which files they came from.

[![Environment Manager showing the resolved dev URL and the local log level override](docs/screenshots/02-environment-manager.png)](docs/screenshots/02-environment-manager.png)

[Explore the profile selector, project menu and properties](docs/screenshots/README.md)

## Try a local build

1. With a JDK 21 installation, run `./mvnw -U -e clean verify` or `.\mvnw.cmd -U -e clean verify` on Windows.
2. In **Help → Install New Software → Add → Archive**, select the ZIP under `releng/com.envsync.repository/target/`. Review the provider and trust details before installation. Restart the IDE.
3. In a test project, create `.env` with `APP_COLOR=blue` and `.env.dev` with `APP_COLOR=green`.
4. Select **EnvSync → Active Profile → dev**. In Run Configurations open **EnvSync**, enable injection and prefer the EnvSync launcher for Run and Debug. Apply.
5. Run the project and inspect `System.getenv("APP_COLOR")` at a breakpoint. Expect `green` unless a local override wins.

Values are visible in the UI. Keep private files out of version control. Review old launch files for persisted values before sharing them.

| For | Start here |
| --- | --- |
| Installation, upgrades and removal | [Installation](docs/installation.md) |
| Profiles, editing and launch settings | [Configuration](docs/configuration.md) |
| Unexpected values or installer failures | [Troubleshooting](docs/troubleshooting.md) |
| Vulnerability reporting | [Security](SECURITY.md) |
| Source and tests | [Contributing](CONTRIBUTING.md) |
| Release status and history | [Roadmap](ROADMAP.md) · [Changes](CHANGELOG.md) · [Release runbook](docs/releasing.md) |

[Source](https://github.com/shubhampatel9395/envsync) · [EPL-2.0](LICENSE) · [Notices](NOTICE)
