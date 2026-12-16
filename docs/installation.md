# Install EnvSync in Eclipse or Spring Tool Suite

**EnvSync 1.0.0 is in preparation and will be unsigned.** You can test a local build now. The release ZIP and public update site instructions apply after publication.

Use Eclipse 2024-09 or later with Java Development Tools (JDT), or a compatible Spring Tool Suite (STS) installation. Run the IDE on Java 21. For a trial, use a separate IDE installation and a disposable workspace. Back up project files and launch configurations before upgrading.

## Choose a source

- **Local build** — Follow the [build instructions](../README.md#try-a-local-build). Use the ZIP under `releng/com.envsync.repository/target/`. The release checksum does not apply to a local build.
- **Release ZIP** — After publication, download `envsync-p2-repo-1.0.0.zip` and `envsync-p2-repo-1.0.0.zip.sha256` from the same [EnvSync release](https://github.com/shubhampatel9395/envsync/releases). Verify the ZIP below before opening it in the IDE.
- **Update site** — After publication, use `https://shubhampatel9395.github.io/envsync/update/`. This is the planned Eclipse repository address. You do not need a ZIP for this method.

## Verify the release ZIP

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

## Install in the IDE

1. Open **Help → Install New Software… → Add…** and name the source **EnvSync**.
2. For a local or release ZIP, choose **Archive…** and select the unopened ZIP. For the update site, paste the address into **Location**. Confirm and wait for the list to load.
3. Select **EnvSync for Eclipse** and choose **Next**. Review the version, dependencies and EPL-2.0 license. Accept the license if you agree and choose **Finish**.
4. Review any trust prompts as described below. Restart the IDE when prompted.

The ZIP is an Eclipse p2 repository. Do not copy individual JARs into `dropins`. Installing from an archive without network access requires all necessary dependencies to be available locally.

## Review trust prompts

Eclipse may ask whether you trust a repository or show **Trust Artifacts** for unsigned content. Check the repository address, component names and versions. The feature lists **EnvSync Contributors** as its provider. This label does not authenticate the publisher.

Proceed only if you trust the source, understand the risk and your organization permits unsigned plug-ins. Cancel if you see unfamiliar components or cannot verify the source. If your organization blocks unsigned software, ask your administrator to review the release. Never disable verification or enable blanket trust. The absence of a prompt does not establish that a build is signed.

See [Eclipse trust settings](https://help.eclipse.org/latest/topic/org.eclipse.platform.doc.user/reference/ref-p2-trust.htm) for details.

## Confirm the installation

Open **Help → About → Installation Details**. On macOS, look for **About** in the application menu. Under **Installed Software**, find **EnvSync for Eclipse**. Under **Plug-ins**, look for `com.envsync.core` and `com.envsync.eclipse`.

Right-click an open Java project and check for **EnvSync → Environment Manager**. Use the [sample launch](../README.md#try-a-local-build) to verify profile selection with synthetic data. See [Troubleshooting](troubleshooting.md) if any step fails.

## Update or uninstall

- **Update** — With the published update site enabled, use **Help → Check for Updates**. If you installed from a ZIP, add the update site after publication or install a newer verified ZIP.
- **Uninstall** — Switch affected launch configurations back to their native launchers and apply the changes. In **Installation Details → Installed Software**, select **EnvSync for Eclipse → Uninstall…**. Restart and check that the EnvSync menu and toolbar are gone.
- **Recover** — If available, use **Installation Details → Installation History → Revert** to restore an earlier IDE configuration. Restore project files separately from your backups if needed.
