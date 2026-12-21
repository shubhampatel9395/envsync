![EnvSync — Pick a profile. Run your project.](docs/branding/banner.svg)

Manage `.env` files and switch launch profiles in Eclipse and Spring Tool Suite. Select a profile from the toolbar, trace values to their source in Environment Manager, or pin a profile to one launch. EnvSync reads saved project files each time you run or debug.

## Install EnvSync 1.0.0

Use Java 21 with Eclipse 2024-09 or later and JDT, or a compatible Spring Tool Suite installation. Spring Tools is optional for Java projects.

[![Drag to a running Eclipse IDE with Marketplace Client to install EnvSync](https://marketplace.eclipse.org/modules/custom/eclipsefdn/eclipsefdn_marketplace/images/btn-install.svg)](https://marketplace.eclipse.org/marketplace-client-intro?mpc_install=7589461)  [EnvSync on Eclipse Marketplace](https://marketplace.eclipse.org/content/envsync-eclipse)

1. Open **Help → Eclipse Marketplace** and search for `EnvSync`.
2. Choose **EnvSync for Eclipse** by Shubham Patel and click **Install**.
3. Review the selected feature, license and trust prompts. Restart the IDE when prompted.

If your IDE lacks Marketplace Client, use the [update site or ZIP](docs/installation.md#choose-a-source).

**This release is unsigned.** Read the [installation and trust guide](docs/installation.md#review-trust-prompts) before accepting any prompts. You can also [download the release ZIP and checksum](https://github.com/shubhampatel9395/envsync/releases/tag/v1.0.0).

## See where a value comes from

With **dev** selected, `.env.dev` supplies the host for the URL defined in `.env`. Environment Manager shows which definitions won and which files they came from.

[![Environment Manager showing the resolved dev URL and the local log level override](docs/screenshots/02-environment-manager.png)](docs/screenshots/02-environment-manager.png)

[Explore the profile selector, project menu and properties](docs/screenshots/README.md)

## Verify your first launch

1. In a test project, create `.env` with `APP_COLOR=blue` and `.env.dev` with `APP_COLOR=green`.
2. Select **EnvSync → Active Profile → dev**. In Run Configurations open **EnvSync**, enable injection and prefer the EnvSync launcher for Run and Debug. Apply.
3. Run the project and inspect `System.getenv("APP_COLOR")` at a breakpoint. Expect `green` unless a local override wins.

Values are visible in the UI. Keep private files out of version control. Review old launch files for persisted values before sharing them.

## Try a local build

1. With a JDK 21 installation, run `./mvnw -U -e clean verify` or `.\mvnw.cmd -U -e clean verify` on Windows.
2. In **Help → Install New Software → Add → Archive**, select the ZIP under `releng/com.envsync.repository/target/`. Review the provider and trust details before installation. Restart the IDE.

| For | Start here |
| --- | --- |
| Installation, upgrades and removal | [Installation](docs/installation.md) |
| Profiles, editing and launch settings | [Configuration](docs/configuration.md) |
| Unexpected values or installer failures | [Troubleshooting](docs/troubleshooting.md) |
| Vulnerability reporting | [Security](SECURITY.md) |
| Source and tests | [Contributing](CONTRIBUTING.md) |
| Release status and history | [Roadmap](ROADMAP.md) · [Changes](CHANGELOG.md) · [Release runbook](docs/releasing.md) |

[Source](https://github.com/shubhampatel9395/envsync) · [EPL-2.0](LICENSE) · [Notices](NOTICE)
