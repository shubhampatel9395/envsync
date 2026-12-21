# Changelog

## 2026-12-21 — Distribution

EnvSync 1.0.0 is available through [Eclipse Marketplace](https://marketplace.eclipse.org/content/envsync-eclipse). The plug-in binaries and update site are unchanged.

## [1.0.0](https://github.com/shubhampatel9395/envsync/releases/tag/v1.0.0) — 2026-12-16 (UTC)

- Project profile switching, automatic detection and fixed launch profiles.
- Java and optional Spring Boot launch integration with fresh runtime resolution.
- Environment Manager, source editing, template creation and explicit Properties saves.
- Quoted hash handling and safeguards for stale or ambiguous edits.
- Removed bulk launch export pending a safer design. Review older launches for previously persisted values.
- Maven and Tycho build with a checksum-pinned Maven distribution. Standardized source, license and support metadata.

- Automated p2 inventory validation, SHA-256 release manifests, protected release and Pages workflows.
- Disposable Eclipse SDK provisioning and Jupiter regression checks. Local composite rehearsal supports withdrawal without overwriting release children.

Manual checks confirmed Java Run, Debug and Relaunch in STS, Spring Boot functionality and operation in plain Eclipse. See the [installation guide](docs/installation.md) for the unsigned release.
