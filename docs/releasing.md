# Publishing factorio-mcp

For maintainers preparing a GitHub Release, npm publication or both. Use the
[development guide](../development.md) for ordinary builds and local package checks.
The [CI workflow](../.github/workflows/ci.yml) builds and verifies pull requests and pushes
with read-only permissions. It cannot publish. A newer check for the same ref cancels an older one.

## Prepare the candidate

1. Set `ProjectInfo.VERSION` in [ProjectInfo.kt](../buildSrc/src/main/kotlin/com/hiczp/factorio/mcp/buildlogic/ProjectInfo.kt).
   Gradle, the npm manifests and the MCP handshake use this value. Check it with
   `./gradlew --quiet printVersion` or `.\gradlew.bat --quiet printVersion` on Windows.
   The metadata job checks SemVer before building, including numeric prerelease identifiers.
2. Review the [enabled platform matrix](../.github/release-platforms.json) against the implemented
   targets. Run [local npm verification](../development.md#local-npm-verification) and
   [manual acceptance](../development.md#manual-tests-for-agents) for the release candidate.
   CI has no game installation. Keep the evidence for those checks separate.
3. Confirm that the selected commit includes the intended source, version and documentation.
   Check existing tags, releases and package versions before starting a run.

## Configure npm trusted publishing

Before switching to trusted publishing, create the `npm`
[GitHub environment](https://github.com/czp3009/factorio-mcp/settings/environments).
Restrict deployments to `master` and any release tags you explicitly trust. Only the npm job uses
this environment and requests `id-token: write`. It runs on a GitHub-hosted runner and uses the npm
CLI's built-in OIDC authentication. No npm secret is required.

In **Settings > Trusted publishing** on npm, add a GitHub Actions publisher separately for
`@czp3009/factorio-mcp`, `@czp3009/factorio-mcp-linux_x64` and `@czp3009/factorio-mcp-mingw_x64`.
Use these settings for each package, including any new platform package.

| Field | Value |
|---|---|
| Organization or user | `czp3009` |
| Repository | `factorio-mcp` |
| Workflow filename | `release.yml` |
| Environment name | `npm` |
| Allowed actions | Enable direct `npm publish`. Separate `npm dist-tag` access is unnecessary. |

Create the connections when ready to publish. Each new connection
[expires after two days](https://docs.npmjs.com/trusted-publishers/#trusted-publisher-configuration-expiry)
unless it has published successfully. After confirming publication of all packages, remove the old
GitHub secret and revoke the corresponding npm token. Consider disabling token-based publishing
in each package's settings.

## Choose a destination

Open **Actions > Release > Run workflow**, select the branch or tag and choose a destination.
The [release workflow](../.github/workflows/release.yml) must exist on the default branch.
For npm, choose a ref permitted by the `npm` environment.

| Destination | Publication |
|---|---|
| `github` (default) | Create a GitHub Release with a ZIP per platform. |
| `npm` | Publish the enabled platform packages followed by the launcher. |
| `all` | Publish to both destinations from one build. |

Only the GitHub Release job requests `contents: write`. Repository policies must allow
`GITHUB_TOKEN` to create releases and tags.

## Verify the handoff

The release workflow calls the [build workflow](../.github/workflows/build.yml).
Each enabled host runs `build` and the
corresponding `verifyNpm<target>Package` together on its own runner. Runners can work in parallel.
For a failed build, inspect its test artifact, including Gradle, CTest, stdio and npm reports.
The workflow retains reports for seven days. A cache miss downloads dependencies without
changing which checks run.

Each runner supplies a release executable and adjacent library from
`build/bin/<target>/releaseExecutable/` plus its verified platform tarball from
`build/kotlinNativeNpmPublishing/tarballs/`. The Linux runner also supplies the verified `main.tgz`.
Publication starts after all enabled builds succeed and reuses the plugin's archives unchanged.
Packing the staging directories again would discard the verified archive permissions.
Check each requested destination independently.

- **GitHub**. The workflow preserves permissions through intermediate TAR files and uploads
  `factorio-mcp-<version>-<platform>.zip` archives. Tag `v<version>` must resolve to the selected
  commit if it already exists. Existing releases are never replaced.
- **npm**. The workflow compares the exact names and versions of all platform archives with the
  launcher manifest. Missing, extra, duplicate or stale packages stop publication. The platform
  packages publish sequentially. A platform failure prevents publishing the launcher.
- **Prereleases**. npm uses `next` for prereleases and `latest` for stable versions. GitHub marks
  prereleases and keeps them out of the latest release slot. Build metadata alone does not make
  a prerelease.

## Recover from a failed publication

All destinations share a concurrency group. A newer pending request can replace an older
pending request while the active publication continues. Check the selected ref and logs before
queueing another run.

GitHub and npm can publish concurrently. A failed destination or package does not roll back
earlier uploads. Compare published versions, assets and tags with the run's artifacts before
retrying. Use a new version for changed artifacts. Existing npm versions cannot be overwritten.
