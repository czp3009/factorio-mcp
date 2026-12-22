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

## Choose a destination

Open **Actions**, pick an entry point and use **Run workflow** to select a branch or tag.
The entry point must exist on the default branch for manual dispatch.

| Workflow | Publication | Required access |
|---|---|---|
| [github-release](../.github/workflows/github-release.yml) | One GitHub Release with a ZIP per platform | Repository policies must permit release and tag creation with `GITHUB_TOKEN`. |
| [npm-release](../.github/workflows/npm-release.yml) | All enabled platform packages followed by the launcher | Configure the `NPM_TOKEN` repository secret. |
| [all-release](../.github/workflows/all-release.yml) | Both destinations from one build | Both sets of permissions. |

For npm, use credentials that allow unattended publication of `@czp3009/factorio-mcp`,
`@czp3009/factorio-mcp-linux_x64` and `@czp3009/factorio-mcp-mingw_x64`. The workflow checks the
secret's presence before building. Only the registry can confirm publication access.
The GitHub-only workflow needs no npm credentials. Only the GitHub publication job uses
`contents: write`. The other jobs retain read-only repository permissions.

## Verify the handoff

The shared [release workflow](../.github/workflows/release.yml) calls the
[build workflow](../.github/workflows/build.yml). Each enabled host runs `build` and the
corresponding `verifyNpm<target>Package` together on its own runner. Runners can work in parallel.
For a failed build, inspect its test artifact, including Gradle, CTest, stdio and npm reports.
The workflow retains reports for seven days. A cache miss downloads dependencies without
changing which checks run.

Each runner supplies a release executable and adjacent library from
`build/bin/<target>/releaseExecutable/` plus its verified platform tarball. The Linux runner also
supplies the verified launcher. Publication starts after all enabled builds succeed and reuses
these artifacts without rebuilding. Check each requested destination independently.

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

The three entry points share a concurrency group. A newer pending request can replace an older
pending request while the active publication continues. Check the selected ref and logs before
queueing another run.

GitHub and npm can publish concurrently. A failed destination or package does not roll back
earlier uploads. Compare published versions, assets and tags with the run's artifacts before
retrying. Use a new version for changed artifacts. Existing npm versions cannot be overwritten.
