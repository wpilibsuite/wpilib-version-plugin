# WPILib Versioning Plugin

![CI](https://github.com/wpilibsuite/wpilib-version-plugin/workflows/CI/badge.svg)

This Gradle plugin is responsible for generating a version number scheme we use in WPILib. This is used by most of the other WPILib projects.

## Version scheme

The default format for annotated git tags is

```
v<year>.<imageBreaking>-<WPILibBreaking>.<WPILibNonBreaking>[-<qualifier>]
```

Examples:

```
v2027.1-1.0-beta   first beta WPILib release
v2027.1-1.0        first beta WPILib release (without optional beta qualifier)
v2027.10-1.0       FRC kickoff release
v2027.10-1.1       nonbreaking WPILib update
v2027.10-2.0       breaking WPILib change against the same image
v2027.20-1.0       FTC kickoff release
```

* `<year>` is a four-digit season year.
* `<imageBreaking>` and `<WPILibBreaking>` start at `1` and indicate ABI incompatibility.
* `<WPILibNonBreaking>` starts at `0`.
* `<qualifier>` is an optional unnumbered prerelease qualifier: lowercase `alpha`, `beta`, or
  `rc` (for example, `v2027.1-1.0-beta`). The qualifier is only used to help users understand the provenance of the release. A version number should always be bumped when changing the qualifier. For example an rc that comes after `v2027.1-1.0-beta` with only non-breaking WPILib changes should be `v2027.1-1.1-rc`.

Release builds emit the tag without the leading `v`. Non-release builds also append
`-<commits>-g<sha>` and `-dirty` when applicable. The qualifier, when present, appears immediately
after the core version and before any timestamp, commit, or dirty suffix. Local builds (when
`buildServerMode` is `false`) insert `424242` after the hyphen following the image-breaking number
and append a timestamp so they sort first, for example `2027.1-424242.1.0-beta-20160803132333`.

### Keeping the old format

For projects that use `v<year>.<image>.<nonbreaking>` tags, enable the old format in `build.gradle`.

```groovy
wpilibVersioning {
    useLegacyVersionFormat = true
}
```

In legacy tags, `<year>` can be one or more digits. With this flag, release builds on a build
server preserve the first component and any numbered `alpha`, `beta`, or `rc` qualifier without
a migration warning. For example, `v27.1.0-beta-2` produces `27.1.0-beta-2`.
Local builds insert `424242` after the year, for example
`2027.424242.10.3-20160803132333`. A new-format tag such as `v2027.10-1.0` produces an empty
version in this mode.

### Migrating old tags

With `useLegacyVersionFormat` left at its default of `false`, old `YEAR.MAJOR.MINOR` tags are mapped to
`YEAR.0-MAJOR.MINOR` (for example, `v2027.1.0` becomes `2027.0-1.0`) and the plugin prints a warning
that migration to the new tag format is needed. Old `alpha` / `beta` / `rc` qualifiers are accepted
but ignored during migration. The first component stays unchanged, so `v27.1.0-beta-2` becomes
`27.0-1.0`. The `0` image-breaking number ensures the first new-format
release for that year sorts above the migrated version.

## Building

This plugin is written in Java and built with Gradle. To build, run:

```bash
./gradlew build
```

For a full list of tasks, see the output of:

```bash
./gradlew tasks
```

Note that you will not be able to publish to plugins.gradle.org. To get a new version uploaded, contact 333fred.

To publish for local testing, use the following command:

```bash
./gradlew publishToMavenLocal
```

You will then be able to use the `plugins` block with an updated version. You will need to ensure your plugin management is setup in your `settings.gradle` as well. We use the following:

```groovy
pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()
    }
}
```

## Usage

To use this plugin in your program with a recent version of Gradle, use the following snippet:

```gradle
plugins {
  // NOTE: Substitute latest-version with the latest published version
  id "org.wpilib.WPILibVersioningPlugin" version "latest-version"
}
```

This plugin introduces the `wpilibVersioning` extension:

```gradle
wpilibVersioning {
    // Set to true to keep v<year>.<image>.<nonbreaking> tags in the old format.
    useLegacyVersionFormat = false

    /*
     * Set to true for CI/build-server builds. When false, the plugin inserts
     * 424242 before the last two version numbers so local artifacts resolve
     * first. Non-release local builds also append a timestamp.
     */
    buildServerMode = true

    /*
     * Set to true for official releases. This emits only the core version (no
     * timestamp, commit count/SHA, or dirty marker) and lets CI use the tag from
     * GITHUB_REF instead of git describe.
     */
    releaseMode = false

    /*
     * Set to true to let git describe consider lightweight tags as well as
     * annotated tags. The default, false, considers annotated tags only.
     */
    useAllTags = false

    // Optional: restrict which tags git describe considers.
    // addMatchGlob('v[0-9]*')

    // For internal testing use only. Do not use outside of test code.
    // time = '20160803132333'
}
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md)
