package org.wpilib.versioning;

import org.eclipse.jgit.api.DescribeCommand;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.errors.InvalidPatternException;
import org.gradle.api.Project;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GitVersionProvider implements WPILibVersionProvider {
    // A valid version string from git describe takes the form of
    // v2027.1-1.0-1-gbd478ea, where everything after v2027.1-1.0 is optional.
    // The default version format is:
    // v<year>.<imageBreaking>-<WPILibBreaking>.<WPILibNonBreaking>[-<qualifier>]
    // Breaking numbers start at 1 and nonbreaking numbers start at 0. The
    // optional qualifier is alpha, beta, or rc (without a number), e.g.
    // v2027.1-1.0-beta.

    static final String year = "year";
    static final String imageBreaking = "imageBreaking";
    static final String WPILibBreaking = "WPILibBreaking";
    static final String WPILibNonBreaking = "WPILibNonBreaking";

    private static final String mainVersionRegex = "v(?<" + year + ">[1-9][0-9]{3})"
            + "\\.(?<" + imageBreaking + ">[1-9][0-9]*)"
            + "-(?<" + WPILibBreaking + ">[1-9][0-9]*)"
            + "\\.(?<" + WPILibNonBreaking + ">(?:0|[1-9][0-9]*))";

    public static String getMainVersionRegex() {
        return mainVersionRegex;
    }

    // An optional prerelease qualifier may follow the main version, e.g.
    // v2027.1-1.0-beta. Only lowercase alpha, beta, or rc without a number is
    // accepted. The qualifier is carried through to the generated version
    // verbatim; it is not used for version comparisons.
    static final String qualifier = "qualifier";
    private static final String qualifierRegex = "-(?<" + qualifier + ">(alpha|beta|rc))";

    public static String getQualifierRegex() {
        return qualifierRegex;
    }

    // This is the number of commits since the last annotated tag, and the commit
    // hash of the latest commit. This introduces two capturing groups, one for
    // the number of commits, 'commits', and one for the commit hash, 'sha'.
    static final String commits = "commits";
    static final String sha = "sha";
    private static final String commitsRegex = "-(?<" + commits + ">[0-9]+)-(?<" + sha + ">g[a-f0-9]+)";

    public static String getCommitsRegex() {
        return commitsRegex;
    }

    // Legacy tags use YEAR.IMAGE.NONBREAKING, where YEAR can be any sequence of digits.
    // The default format maps them to YEAR.0-IMAGE.NONBREAKING.
    // Legacy mode preserves the tag and its optional qualifier.
    static final String legacyMajor = "major";
    static final String legacyMinor = "minor";
    static final String legacyQualifier = "legacyQualifier";
    private static final String legacyMainVersionRegex = "v(?<" + year + ">[0-9]+)"
            + "\\.(?<" + legacyMajor + ">(?:0|[1-9][0-9]*))"
            + "\\.(?<" + legacyMinor + ">(?:0|[1-9][0-9]*))";
    private static final String legacyQualifierRegex = "-(?<" + legacyQualifier + ">(alpha|beta|rc)-[0-9]+)";

    static final Pattern legacyVersionRegex = Pattern
            .compile("^" + legacyMainVersionRegex + "(" + legacyQualifierRegex + ")?" + "(" + commitsRegex + ")?$");

    public static Pattern getLegacyVersionRegex() {
        return legacyVersionRegex;
    }

    // This is the final regex. The main version is the only required element.
    // A fully expanded version of the regex is copied below:
    // ^v(?<year>[1-9][0-9]{3})\.(?<imageBreaking>[1-9][0-9]*)-(?<WPILibBreaking>[1-9][0-9]*)\.(?<WPILibNonBreaking>(?:0|[1-9][0-9]*))(-(?<qualifier>(alpha|beta|rc)))?(-(?<commits>[0-9]+)-(?<sha>g[a-f0-9]+))?$
    static final Pattern versionRegex = Pattern
            .compile("^" + mainVersionRegex + "(" + qualifierRegex + ")?" + "(" + commitsRegex + ")?$");

    public static Pattern getVersionRegex() {
        return versionRegex;
    }

    private static Matcher matchTag(Pattern pattern, String tag) {
        if (tag == null) {
            return null;
        }
        Matcher match = pattern.matcher(tag);
        return match.matches() ? match : null;
    }

    private File getGitDir(File currentDir) {
        if (new File(currentDir, ".git").exists())
            return currentDir;

        if (currentDir.getParentFile() == null)
            return null;

        return getGitDir(currentDir.getParentFile());
    }

    public String getVersion(WPILibVersioningPluginExtension extension, Project project, boolean allTags,
            List<String> matchGlobs) {
        try {
            String tag = null;
            boolean isDirty = false;

            String ciEnv = System.getenv("CI");

            // Check to see if we are running on CI
            if (ciEnv != null && ciEnv.equals("true")) {
                String githubRef = System.getenv("GITHUB_REF");
                if (extension.isReleaseMode() && githubRef != null && githubRef.startsWith("refs/tags/")) {
                    tag = githubRef.replace("refs/tags/", "");

                    System.out.println("GitHub provided a tag via the GITHUB_REF environment variable: " + githubRef);
                }
            }

            if (tag == null) {
                // We are not on CI or CI failed to provide a tag, need to use git
                // Determine the version number and make it available on our plugin extension
                File gitDir = getGitDir(project.getRootProject().getRootDir());
                // If no git directory was found, print a message to the console and return an
                // empty string
                if (gitDir == null) {
                    System.out.println("No .git was found in " + project.getRootProject().getRootDir()
                            + ", or any parent directories of that directory.");
                    System.out.println("No version number generated.");
                    return "";
                }

                try (Git git = Git.open(gitDir)) {
                    DescribeCommand describe = git.describe();
                    describe.setAlways(false);
                    describe.setLong(false);
                    describe.setTags(allTags);
                    describe.setMatch(matchGlobs.toArray(String[]::new));
                    tag = describe.call();

                    List<GitTag> tags = git.tagList().call().stream().map(x -> GitTag.fromRef(git, x)).filter(x -> x != null).toList();

                    GitTag describeTag = null;

                    if (tag != null && tags != null) {
                        // Find tag hash that starts with describe
                        for (GitTag tg : tags) {
                            if (tag.startsWith(tg.getName())) {
                                describeTag = tg;
                                break;
                            }
                        }

                    }

                    // If we found the tag matching describe
                    if (describeTag != null) {

                        String commitId = describeTag.getCommitId();

                        GitTag newestTag = tags.stream()
                                .filter(x -> x.getCommitId().equals(commitId))
                                .sorted((x, y) -> x.getDateTime().compareTo(y.getDateTime()))
                                .reduce(null, (x, y) -> y);

                        // Replace describe tag with newest
                        tag = tag.replace(describeTag.getName(), newestTag.getName());
                    }

                    isDirty = !git.status().call().isClean();
                }
            }

            boolean useLegacyFormat = extension.isUseLegacyVersionFormat();
            Matcher match = matchTag(legacyVersionRegex, tag);
            boolean isLegacyTag = match != null;
            if (!isLegacyTag && !useLegacyFormat) {
                match = matchTag(versionRegex, tag);
            }

            if (match == null) {
                System.out.println("Tag is " + tag + ". This does not match the expected version number pattern.");
                System.out.println("No version number was generated.");
                return "";
            }

            StringBuilder versionBuilder = new StringBuilder(match.group(year)).append('.');
            if (!useLegacyFormat) {
                versionBuilder.append(isLegacyTag ? "0" : match.group(imageBreaking)).append('-');
            }

            // Insert 424242 before the last two numbers so local builds resolve first.
            if (!extension.isBuildServerMode()) {
                versionBuilder.append("424242.");
            }

            versionBuilder.append(match.group(isLegacyTag ? legacyMajor : WPILibBreaking))
                    .append('.').append(match.group(isLegacyTag ? legacyMinor : WPILibNonBreaking));

            if (useLegacyFormat && match.group(legacyQualifier) != null) {
                versionBuilder.append('-').append(match.group(legacyQualifier));
            } else if (!isLegacyTag && match.group(qualifier) != null) {
                versionBuilder.append('-').append(match.group(qualifier));
            }

            // For official builds, stop here. No date or repo status accounted for.
            // Otherwise, keep appending new version elements.
            if (!extension.isReleaseMode()) {
                // Build-server builds omit the date.
                // This simplifies publishing because multiple commit builds can't happen.
                if (!extension.isBuildServerMode()) {
                    versionBuilder.append('-').append(extension.getTime().get());
                }

                if (match.group(commits) != null && match.group(sha) != null)
                    versionBuilder.append('-').append(match.group(commits))
                            .append('-').append(match.group(sha));

                if (isDirty)
                    versionBuilder.append("-dirty");
            }

            String generatedVersion = versionBuilder.toString();

            if (isLegacyTag && !useLegacyFormat) {
                System.out.println("Warning: Tag " + tag + " uses the old YEAR.MAJOR.MINOR format. "
                        + "Migration to the new tag format "
                        + "v<year>.<imageBreaking>-<WPILibBreaking>.<WPILibNonBreaking>[-<qualifier>] is needed. "
                        + "Generated version: " + generatedVersion);
            }

            return generatedVersion;
        } catch (IOException | GitAPIException | InvalidPatternException e) {
            throw new RuntimeException("Error determining git version", e);
        }
    }

}
