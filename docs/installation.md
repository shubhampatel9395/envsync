# Install EnvSync in Eclipse or Spring Tool Suite

**EnvSync 1.0.0 is available and unsigned.** Review the [trust prompts](#review-trust-prompts) before installing.

Use Eclipse 2024-09 or later with Java Development Tools (JDT), or a compatible Spring Tool Suite (STS) installation. Run the IDE on Java 21. For a trial, use a separate IDE installation and a disposable workspace. Back up project files and launch configurations before upgrading.

## Install from Eclipse Marketplace

1. In Eclipse or STS, open **Help → Eclipse Marketplace** and search for `EnvSync`.
2. Find [EnvSync for Eclipse](https://marketplace.eclipse.org/content/envsync-eclipse) by Shubham Patel. Choose **Install** and confirm the EnvSync feature.
3. Review the license and [trust prompts](#review-trust-prompts). Version 1.0.0 is unsigned. Continue only if you trust the source and your organization permits it.
4. Restart the IDE and [confirm the installation](#confirm-the-installation).

If the Marketplace menu is missing, use one of the alternatives below.

## Choose a source

- **Update site** — Paste `https://shubhampatel9395.github.io/envsync/update/` into the IDE. This address stays the same across releases.
- **Release ZIP** — Download `envsync-p2-repo-1.0.0.zip` and `envsync-p2-repo-1.0.0.zip.sha256` from [GitHub Releases](https://github.com/shubhampatel9395/envsync/releases/tag/v1.0.0). Verify the ZIP below. The source code archives cannot be installed through p2.
- **Local build** — Follow the [build instructions](../README.md#try-a-local-build). Use the ZIP under `releng/com.envsync.repository/target/`. The release checksum applies only to the published ZIP.

## Verify the release ZIP

Compare the SHA-256 digest with this value for the 1.0.0 ZIP.

`77a8d4db91b9097248db358191b6fffb07d29af7a6a0a2f351c56c1e374598dc`

Save both files in the same folder, keep their original names and open a terminal there. Use the command for your platform.

**Windows PowerShell**

~~~powershell
$zip = 'envsync-p2-repo-1.0.0.zip'
$expected = ((Get-Content -Raw -LiteralPath "$zip.sha256" -ErrorAction Stop).Trim() -split '\s+')[0]
$actual = (Get-FileHash -LiteralPath $zip -Algorithm SHA256 -ErrorAction Stop).Hash
if ($expected -ne $actual) { throw 'Checksum mismatch. Do not install.' }
"SHA-256 verified for $zip"
~~~

**Linux**

~~~sh
sha256sum -c envsync-p2-repo-1.0.0.zip.sha256
~~~

**macOS**

~~~sh
shasum -a 256 -c envsync-p2-repo-1.0.0.zip.sha256
~~~

Expect `SHA-256 verified` in PowerShell or `OK` beside the ZIP name on Linux and macOS. If verification fails, stop. A match confirms that the ZIP agrees with the checksum file. It cannot establish who produced the files. Confirm the release source and compare against an independently trusted digest when available.

## Install from an update site or archive

1. Open **Help → Install New Software… → Add…** and name the source **EnvSync**.
2. For a local or release ZIP, choose **Archive…** and select the unopened ZIP. For the update site, paste the address into **Location**. Confirm and wait for the list to load.
3. Expand the category and select **EnvSync for Eclipse**. Choose **Next**. Review dependencies and the version. For 1.0.0, expect `1.0.0.v20261216192529`. Review the [EPL-2.0 license](../LICENSE) and accept it if prompted and you agree. Choose **Finish**.
4. Review any trust prompts as described below. Restart the IDE when prompted.

The ZIP is an Eclipse p2 repository. Do not copy individual JARs into `dropins`. Installing from an archive without network access requires all necessary dependencies to be available locally.

## Review trust prompts

Eclipse can ask two separate questions. Prompt order and saved trust decisions can vary between installations.

- **Trust Authorities** — Expand the entry for `https://shubhampatel9395.github.io` and check the update-site address and listed units. HTTPS protects the connection. It does not authenticate the plug-in publisher.
- **Trust Artifacts** — Inspect **Unsigned**. The 1.0.0 repository contains `com.envsync.core`, `com.envsync.eclipse` and `com.envsync.feature`, all version `1.0.0.v20261216192529`. The installable group is `com.envsync.feature.feature.group`. The provider label alone cannot prove who built the files.

For a one-time decision, clear **Remember selected authorities** or **Remember selected signers**. Leave both **Always trust** options off. Review every entry before using **Trust Selected**. If other bundles appear or a certificate has expired, cancel and [check the installation sources](troubleshooting.md) before continuing.

Proceed only if you trust the source, understand the risk and your organization permits unsigned plug-ins. Cancel if you see unfamiliar components or cannot verify the source. If your organization blocks unsigned software, ask your administrator to review the release. Never disable verification or enable blanket trust. The absence of a prompt does not establish that a build is signed.

See Eclipse guidance on [repository authorities](https://help.eclipse.org/latest/topic/org.eclipse.platform.doc.user/reference/ref-p2-trust-authority.htm) and [artifact trust](https://help.eclipse.org/latest/topic/org.eclipse.platform.doc.user/reference/ref-p2-trust.htm) for details.

## Confirm the installation

Open **Help → About → Installation Details**. On macOS, look for **About** in the application menu. Under **Installed Software**, find **EnvSync for Eclipse**. Under **Plug-ins**, look for `com.envsync.core` and `com.envsync.eclipse`.

Right-click an open Java project and check for **EnvSync → Environment Manager**. Use the [sample launch](../README.md#verify-your-first-launch) to verify profile selection with synthetic data. See [Troubleshooting](troubleshooting.md) if any step fails.

## Update or uninstall

- **Update** — With the published update site enabled, use **Help → Check for Updates**. If you installed from a ZIP, add the update site or install a newer verified ZIP.
- **Uninstall** — Switch affected launch configurations back to their native launchers and apply the changes. In **Installation Details → Installed Software**, select **EnvSync for Eclipse → Uninstall…**. Restart and check that the EnvSync menu and toolbar are gone.
- **Recover** — If available, use **Installation Details → Installation History → Revert** to restore an earlier IDE configuration. Restore project files separately from your backups if needed.
