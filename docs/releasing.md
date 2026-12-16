# EnvSync release and recovery runbook

Commands use Bash or Git Bash, JDK 21, Python 3.11+, Git, tar and the authenticated GitHub CLI. On Windows use mvnw.cmd and a Python 3 interpreter. Run from the repository root.

## Local verification

~~~bash
mvn -U -e clean verify
python3 releng/release/links.py
python3 releng/release/check.py tests
python3 releng/release/p2.py package 1.0.0-rc.1 LOCAL-UNCOMMITTED
python3 releng/release/p2.py verify target/dist 1.0.0-rc.1 LOCAL-UNCOMMITTED
python3 -m unittest discover -s releng/release -p 'test_*.py' -v
python3 releng/release/site_builder.py preview --label 1.0.0-rc.1
python3 releng/release/runtime.py 1.0.0-rc.1 --composite target/preview/update
actionlint
git diff --check HEAD
~~~

A clean build replaces target, including local candidates. Save any evidence first. Packaging deliberately refuses to overwrite files. For an upgrade rehearsal add `--previous /path/to/older/extracted/repository` to runtime.py. Use a **verified** older ZIP, never a personal installation. The runner provisions a fresh Eclipse 4.33 SDK, checks installed roots, uses a separate configuration with a temporary test fragment, runs Jupiter, uninstalls, then installs and removes the composite when supplied. Windows and Linux x86_64 SDK SHA-512 values come from the [Eclipse 4.33 archive](https://archive.eclipse.org/eclipse/downloads/drops4/R-4.33-202409030240/). Pass `--sdk PATH` for a local official archive. On Linux prefix the runtime command with `xvfb-run -a`. macOS CI verifies compilation, core tests and packaging. Live SWT, JDT and STS acceptance are separate on every platform.

For offline site verification, serve target/preview on loopback and compare responses with the generated files. Local HTTP does not validate the permanent host, TLS or CDN caches.

The local preview deliberately rehearses releases/1.0.0/ with candidate bytes. Its catalog says preview, it lives outside target/pages and it cannot be published by the workflows. The local digest describes the current working tree, not a signed release. Never use this preview tree as a deployment source.

## Identity and trust

- Maven development coordinates use 1.0.0-SNAPSHOT. The parent, its five module parents, the core Bnd version, the Eclipse manifest and feature must move together for patches. Keep all existing IDs. A future 1.0.1 update needs 1.0.1-SNAPSHOT, 1.0.1.qualifier and a 1.0.1 core prefix. Reset every gate when changing version.
- The build uses a common UTC Maven build timestamp. Tycho and Bnd produce 1.0.0.vYYYYMMDDHHmmss. The validator requires identical qualifiers and exact feature dependencies. Legacy Tycho builds used a dash after the date. Check actual order, including older development installs. Do not repeat a qualifier with different bytes. Wait for the next second and rebuild only an unreleased candidate if a collision occurs.
- A tag v1.0.0-rc.1 creates a prerelease only. Stable v1.0.0 is a separate approved build with a strictly newer qualifier. Verify upgrade from the RC and previous stable in disposable clients before approval. A stable build runs once for that tag. The protected publish job consumes the tested candidate artifact from the same run. Pages only downloads those released bytes. Do not retag or silently rebuild a published version.
- The current build is unsigned. ZIP SHA-256 and p2 digests prove integrity against a separately reviewed fingerprint. They do not prove who built the software. Check [Eclipse trust behavior](https://help.eclipse.org/latest/topic/org.eclipse.platform.doc.user/reference/ref-p2-trust.htm) on supported hosts. Never disable trust checks, add an unknown key or store signing secrets in the repository. Current gates allow only an explicit unsigned-risk decision. If signing is required, leave them closed. Add a protected signing job using a verified certificate or supported p2 signature mechanism, sign before final metadata, rebuild checksums and test the signed packages. Change the trust gate through review. A Git tag signature alone does not sign JARs.
- The supported build is Maven 3.9.9. Both wrapper scripts use 3.3.4 and the same pinned distribution. The reported Maven 4 testCompileSourceRoots warning was not reproduced on 3.9.9. Tycho 5.0.4 accesses the list in its test compiler. This does not establish which plugin mutated it. Capture a sanitized Maven 4 trace in a separate compatibility job before changing Tycho. No warnings are suppressed.
- Tycho may warn that the locally generated reactor core has no transfer digest. Final p2 artifacts are independently checked against SHA-256 and SHA-512 metadata. Investigate any unexpected remote provenance before release.

## Required repository setup after authorization

1. Review Git author identities, all remote branches and tags, past Actions logs, attached assets and any forks. Rotate any exposed credentials before proceeding. Confirm the repository is shubhampatel9395/envsync. Under Settings → General → Danger Zone, change visibility only after explicit owner approval. Recheck security features and branch rules after a visibility change.
2. Enable Issues, private vulnerability reporting and available secret scanning/push protection in the repository security settings. Under Settings → Actions → General allow the pinned GitHub-owned actions, default to read-only permissions and disable Actions approval of pull requests. Allow the explicit workflow-level write permissions only in trusted jobs. No personal access token is required.
3. Under Settings → Rules → Rulesets protect main against deletion and force pushes. Require pull requests and successful Verify jobs for ubuntu-24.04, windows-2022 and macos-15 after their first runs. Protect v* tags against edits and deletion and restrict creation to authorized maintainers. Keep tag creation restrictions separate from edit and deletion protections. Check that branch and tag protection are active. The gates require [GITHUB_REF_PROTECTED](https://docs.github.com/en/actions/reference/workflows-and-actions/variables). Enable immutable releases if available.
4. Under Settings → Environments create **release** for selected tags v* and **github-pages** for main only. Configure the [review procedure](#solo-maintainer-approvals) before dispatch. See [GitHub environments](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments).
5. Under Settings → Pages select **GitHub Actions** as source, verify the expected default project domain, leave custom domains unset and enforce HTTPS. Do not start a template deployment. See [Pages workflows](https://docs.github.com/en/pages/getting-started-with-github-pages/using-custom-workflows-with-github-pages).
6. Record successful clean hosted builds, artifact digests, current and minimum Eclipse tests, STS tests, trust prompts and maintainer sign-off. Confirm no unreviewed Actions edits. Protect the approval file, workflow files, release tooling and catalog through required maintainer review.

## Solo maintainer approvals

Use this procedure while one person maintains the repository. It separates
the decision to start a build from the decision to publish its output.
It cannot provide independent review by a second person. If policy requires
independent review, use the team settings below or stop.

### Configure before the first release

1. Require pull requests into `main` and all three Verify jobs. For solo operation
   leave mandatory approving reviews and required code-owner reviews off.
   Review the diff and record the decision in a PR comment. A comment alone
   does not satisfy a GitHub rule requiring an approving review.
2. In **Settings → Environments**, open each of `release` and `github-pages`.
   Enable **Required reviewers**, select the maintainer's account and save.
   Leave **Prevent self-review** unchecked for solo operation. Disable
   administrator bypass where available. Restrict each environment to its
   designated refs as described above. Verify the saved settings before dispatch.
3. For a team, require an independent PR review, assign eligible independent
   environment reviewers and enable **Prevent self-review**. Never relax
   existing team protections to get a pending run through.
4. If a required reviewer cannot be configured, stop before dispatch.
   The workflow files name their environments but cannot enforce the
   repository's reviewer settings. Do not rely on a manual trigger alone.

### Review each run

| Decision | Evidence to inspect before approving |
| --- | --- |
| Source and tag | Review the final diff, workflow changes, release tools, version and flags. Confirm the exact merged SHA passed Verify. Obtain separate tag and push authorization. |
| GitHub Release | Wait for the candidate job. Match its protected tag, commit, run ID and attempt. Verify the downloaded ZIP and digest using the commands below. Test those bytes. Approve only the pending **release** job. |
| Pages | Review the separate catalog PR and merged main SHA. Compare each changed child with the reviewed release digest. Inspect the assembled catalog, smoke test and recovery snapshot. Approve only the pending **github-pages** job. |
| Withdrawal or restoration | Record the incident, affected version, unchanged digest and intended active children. Obtain separate rollback approval and repeat the Pages review. |

For each deployment open **Actions → the exact run → Review deployments**.
Select only the intended environment. Record the decision and evidence in
the review comment or linked PR, then choose **Approve and deploy** or
**Reject**. Stop on missing evidence, stale refs, skipped checks or a
digest mismatch. Recheck the evidence after a rerun. Never use a bypass.

Suggested review record for each decision

~~~text
Action and environment
Version and tag
Source SHA and catalog SHA if applicable
Workflow run URL and attempt
Reviewed ZIP SHA-256
Tests, trust prompts and exceptions
Recovery snapshot or first-deployment plan
Decision, maintainer and UTC time
~~~

Keep secrets, local paths and raw logs out of review comments.
See [GitHub deployment review](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/review-deployments).

## Reviewed source change

Use a pull request into main and verify CI for the merged commit. Review
the version and acceptance fields in releng/release/approval.json. The
r1_accepted field records stabilization approval. Distribution and unsigned
artifact risk each require explicit approval through a reviewed change.
Leave publication disabled while either decision is pending. A signed
release needs a reviewed signing and verification workflow before use.

## Release from an authorized tag

Run only after separate tag, push and release authorizations. Inspect the exact approved main commit before tagging. Use an annotated tag or a signed tag if available.

~~~bash
git switch main
git pull --ff-only origin main
test -z "$(git status --porcelain)" || exit 1
SHA=$(git rev-parse HEAD)
git show --stat "$SHA"
VERSION=1.0.0
git tag -a "v$VERSION" "$SHA" -m "EnvSync $VERSION"
git push origin "refs/tags/v$VERSION"
gh workflow run release.yml --ref "v$VERSION" -f version="$VERSION" -f commit="$SHA"
gh run list --workflow release.yml --limit 3
~~~

The release job must pause for review. Use the exact run ID displayed above. Do not approve on a failed or skipped build. Download the manual review artifact and compare its digest to the job summary, then test these exact bytes in Eclipse and STS.

~~~bash
read -r -p 'Candidate run ID: ' RUN
gh run download "$RUN" -n approved-input -D "build/review-$RUN"
python3 releng/release/p2.py verify "build/review-$RUN" "$VERSION" "$SHA"
python3 releng/release/runtime.py "$VERSION" --dist "build/review-$RUN" --provision-only
~~~

After authorized environment review, the job runs [gh release create with --verify-tag](https://cli.github.com/manual/gh_release_create). Verify the published assets against the original digest. If publishing fails, inspect drafts, tags and uploads before retrying the failed job. Never use --clobber. Do not rerun the build to substitute different bytes.

## Add a stable release and deploy

### Version approval rules

Pages checks the live catalog before downloading release assets. All three
approval flags must be JSON booleans set to true. The approval version must
be a stable product number present in the proposed catalog.

- For the first deployment, approve the single active release. For an
  addition, the new version must equal the approved version. This includes
  inactive additions because their files would still have direct URLs.
- Add or restore only one version per deployment. A restore requires
  approval for the version being reactivated. Review the approval record
  explicitly if switching back to an older version. Never copy approvals
  forward to a new release.
- Existing versions retain their original commit and digest. Withdrawing a
  release changes discovery only. For example, withdrawing `1.0.1` can leave
  `1.0.0` active with the approval record still on `1.0.1`. Keep the withdrawn
  entry in the catalog. The environment review remains mandatory.
- If the approval record has already been reset for a future release, stop
  and obtain a reviewed decision for the affected published version before
  rollback. Do not change flags just to make a job pass.

After Pages preparation approval use the **original reviewed SHA-256**, never a digest copied blindly from a downloaded asset. VERSION and SHA are the stable product version and approved tag commit above. Catalog additions and pushes require separate permission.

~~~bash
gh release download "v$VERSION" --dir "build/download-$VERSION"
read -r -p 'Reviewed ZIP SHA-256: ' DIGEST
git switch -c "release/catalog-$VERSION"
python3 releng/release/catalog.py add "$VERSION" --source "build/download-$VERSION" --commit "$SHA" --digest "$DIGEST" > build/proposed.json &&
  cp build/proposed.json releng/release/catalog.json
git diff -- releng/release/catalog.json
git add -- releng/release/catalog.json
git commit -m "Approve EnvSync $VERSION in the stable p2 catalog"
git push -u origin HEAD
gh pr create --base main --fill
~~~

Wait for merged review. After explicit production deployment approval:

~~~bash
git switch main
git pull --ff-only origin main
gh workflow run pages.yml --ref main -f commit="$(git rev-parse HEAD)" -f bootstrap=true
gh run list --workflow pages.yml --limit 3
~~~

Use bootstrap=true **only** for the first deployment with a confirmed 404 for the public catalog. Use bootstrap=false for every later deployment. The protected job checks the reviewed main SHA, rejects missing or changed historical entries, verifies tags, manifests and ZIP digests, tests installation, builds one complete Pages artifact and requests review. Verify its catalog and previous recovery snapshot before authorizing deployment. A failed preflight leaves the current deployment untouched. Post-deployment failures require recovery.

## Public acceptance and rollback

- [ ] Verify anonymous HTTPS at https://shubhampatel9395.github.io/envsync/ and https://shubhampatel9395.github.io/envsync/update/p2.index. Confirm catalog, both composite XML files, child metadata and binaries match. The verification job retries public byte comparisons. Never accept HTML returned for a metadata URL.
- [ ] Test the permanent URL **https://shubhampatel9395.github.io/envsync/update/** in a clean Eclipse and STS installation. Inspect trust, restart and launch. Use another workspace to test ZIP installation. Test Check for Updates, profile switching, cached clients and uninstall. Verify corresponding source and issue links.
- [ ] Archive the reviewed catalog, release SHA, checksums, workflow IDs and github-pages artifact before the next deployment. Keep an independent copy beyond Actions retention. Treat Marketplace submission as a separate approval.

On an incident freeze further deployments, collect sanitized evidence, request explicit rollback approval and notify the owner privately. A withdrawal removes a version from both composite child lists while retaining its immutable directory. It cannot revoke direct downloads or downgrade installed clients. For a compromised version request separate quarantine and credential rotation before serving any affected assets again.

~~~bash
git switch main
git pull --ff-only origin main
git switch -c "release/withdraw-$VERSION"
mkdir -p build
python3 releng/release/catalog.py withdraw "$VERSION" > build/withdraw.json &&
  cp build/withdraw.json releng/release/catalog.json
git diff -- releng/release/catalog.json
git add -- releng/release/catalog.json
git commit -m "Withdraw EnvSync $VERSION from composite discovery"
git push -u origin HEAD
gh pr create --base main --fill
~~~

After merge and explicit deployment approval rerun pages.yml on updated main with bootstrap=false. The first-release fallback generates empty composites and a withdrawal notice. Later rollbacks leave prior active children discoverable. Use restore only for the same reviewed bytes after [version approval](#version-approval-rules). If the live catalog is unreadable or release assets are missing, stop automated deployment. Recover a verified complete snapshot through a separately reviewed protected deployment. Never treat a missing catalog as a fresh site. Confirm anonymous responses and inform affected users about Installation History → Revert or reinstalling an unaffected version. Publish a higher patch after repeating gates. No force-push or retagging.
