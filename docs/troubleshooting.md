# Troubleshooting

| Symptom | Check |
| --- | --- |
| Missing EnvSync tab | Confirm JDT, Java 21 and the installed feature. For Boot, confirm Spring Tools and a supported launch type. |
| Old or missing value | Save files, reload, check the selected project and preferred launcher, fixed profile, spelling, first definition and local overrides. Relaunch the process. |
| Preview differs from the application | Check launch arguments and the Boot profile field. Compare the launch preview with the project-only view. Review native append/replace settings. |
| Edit refused | Save or discard dirty editor buffers and reload. Check links, write permissions and external changes. For computed or inherited keys edit the original definition. Properties requires hard links for new files and atomic moves for replacements. |
| Site unavailable or empty | Paste the [update-site address](installation.md#choose-a-source) into **Help → Install New Software**. Check proxy settings, expand the category and check **Installed Software** if installed items are hidden. |
| Extra bundles or expired certificates | Cancel and inspect **Available Software Sites** and the installation details. A dependency may come from another repository. For an isolated check, retry in a clean compatible IDE with **Contact all update sites during install** cleared. If dependencies are missing, verify their source with your administrator before proceeding. |
| Archive shows no installable items | Select the p2 repository ZIP using **Add → Archive**. A GitHub source archive is not installable. Check for `p2.index` at the ZIP root. |
| Checksum mismatch | Stop. Download the ZIP and its matching checksum again from the same release and [verify both](installation.md#verify-the-release-zip). If they still disagree, report it privately through [Security](../SECURITY.md). |
| Missing requirements | Check the IDE version, Java runtime and installed JDT components. If offline, ask your administrator for the required dependency sites or a compatible IDE. |
| Trust Artifacts appears | EnvSync 1.0.0 is unsigned. [Review the source and listed components](installation.md#review-trust-prompts). Cancel if anything is unexpected. |
| Organization blocks installation | Ask your administrator to review the exact release and its digest. Do not bypass trust settings or use an archive to evade policy. |
| Installation completed but menus are missing | Restart the IDE, [check the installed feature and plug-ins](installation.md#confirm-the-installation), then select an open Java project. Check the Eclipse Error Log for startup errors. |
| Old credential in a launch | Remove only confirmed stale entries yourself, rotate exposed secrets and follow [Security](../SECURITY.md). |

For a reproducible issue include OS, JDK, IDE build, installed EnvSync version and a minimal synthetic example. Review every log and image before sharing.
