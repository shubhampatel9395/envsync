# Security policy

EnvSync 1.0.0 is unsigned. Review the [installation guidance](docs/installation.md#review-trust-prompts) if you encounter unexpected components. [Report a vulnerability privately](https://github.com/shubhampatel9395/envsync/security/advisories/new). Do not post sensitive evidence in an issue or pull request.

Include the affected version, impact and synthetic reproduction steps. Never attach real environment files, launch files, tokens, credentials or raw workspace logs. If data was exposed, revoke or rotate credentials immediately and notify the owner. Removing a tracked file does not remove its history. History changes require separate approval.

EnvSync displays resolved values and passes them to child processes. It is not a secrets vault. Review shared workspaces, screenshots, clipboard history and legacy launch settings before distribution.
