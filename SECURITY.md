# Security policy

No production version has been released. Report suspected vulnerabilities privately via **Security → Report a vulnerability** on [the source repository](https://github.com/shubhampatel9395/envsync) if available. If disabled, request a private contact channel from the maintainer without describing the issue publicly. Do not post sensitive evidence in an issue or pull request.

Include the affected version, impact and synthetic reproduction steps. Never attach real environment files, launch files, tokens, credentials or raw workspace logs. If data was exposed, revoke or rotate credentials immediately and notify the owner. Removing a tracked file does not remove its history. History changes require separate approval.

EnvSync displays resolved values and passes them to child processes. It is not a secrets vault. Review shared workspaces, screenshots, clipboard history and legacy launch settings before distribution.
