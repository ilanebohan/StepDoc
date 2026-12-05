# Changelog

Notable changes to StepDoc, newest first. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

The version number covers what users rely on: the goals of the Maven plugin and their
settings, the `@StepDoc` annotation and the rule ids. Until 1.0.0 a minor version may still
break one of them; such a change is listed under "Changed" or "Removed". The classes of
`stepdoc-core` are not a stable API.

## [Unreleased]

### Fixed

- In HTML and Confluence, the reason of a deprecated step is now introduced by a colon, as in
  Markdown: "Deprecated (since 0.3): use ... instead".
- The README and the user guide now say that `dryRun` is set with `-Dstepdoc.publish.dryRun`
  on the command line.

## [0.4.0] - 2026-12-05

### Added

- `generate` and `publish` show where the `.feature` files use each step: how many step lines,
  in which files, and "Not used" for a step no feature uses. One line counts once, even in a
  background or a scenario outline. On by default (`showUsage`); the feature files are found
  with `featureDirectories`, as for `check`. Nothing is said about usage when the feature files
  cannot be read. In JSON, a step gains a `usage` field.
- Deprecated steps are marked in every format, with their reason: `@Deprecated` or a Javadoc
  `@deprecated` tag on the method, or `@Deprecated` on the class. `since` and `forRemoval` are
  shown when given. In JSON, a deprecated step gains a `deprecated` field.
- Rule `deprecated-step-used` reports each line of a `.feature` file that uses a deprecated
  step, with the reason of the deprecation.

### Changed

- `stepdoc:check` applies the new rule `deprecated-step-used` by default: a build that passed
  may now fail if its feature files use a deprecated step. Leave the rule out of `rules`, or
  set `failOnViolation` to `false`, to keep the previous behavior.

### Fixed

- The HTML page no longer scrolls sideways when a table is wider than the screen, on a phone
  or with long regular expressions: the table scrolls on its own.

## [0.3.0] - 2026-12-04

### Added

- New format `confluence` for `generate`: the body of a Confluence page in storage format,
  written to `steps.confluence.xml`.
- New format `json` for `generate`: the whole catalog as data, written to `steps.json`.
- New goal `publish`: publishes the catalog to a Confluence Cloud page, created the first time,
  updated when the steps change, left alone otherwise. It only overwrites pages it published
  itself, unless `pageId` is given. The API token is read from `STEPDOC_CONFLUENCE_TOKEN`.
- `publish` also works with Confluence Data Center and Server (`<type>data-center</type>`),
  signing in with a personal access token. Experimental: it is tested against the documented
  API, not yet against a real Data Center site.

## [0.2.0] - 2026-11-26

### Added

- A step text or a `@StepDoc` text written as a constant is read, when the constant is declared
  in the scanned sources, in the same file or in another one.
- Parameter types declared with `@ParameterType` are documented: the catalog lists them, each
  `{type}` parameter shows what it matches, and `unused-step` matches them with their own
  regular expression instead of assuming they accept anything.
- Steps written as lambdas (`cucumber-java8`) are found in the classes that implement `En` or
  the interface of another language. The block comment above the call documents the step.
  Parameter types declared with a `ParameterType(...)` call are read too.
- Rule `undefined-step` reports the steps of feature files that no step definition implements.
  Like every rule it applies by default: leave it out of `rules` if your scenarios use steps
  defined outside the scanned sources.
- Rule `ambiguous-step` reports the steps of feature files that several step definitions
  match, which Cucumber refuses to run.
- Setting `sourceDirectories` reads step definitions from several directories as one set of
  sources, for a project that keeps steps in more than one module.

### Changed

- `stepdoc:check` applies two more rules by default, `undefined-step` and `ambiguous-step`: a
  build that passed with 0.1.0 can now fail. Set `rules` to choose the rules that apply.
- The problem reported for a step text that cannot be read now says "cannot be read from the
  scanned sources" instead of "is not a string literal".

## [0.1.0] - 2026-11-24

### Added

- `stepdoc:generate` writes a catalog of the Cucumber step definitions of a project, in
  Markdown and HTML, from the sources alone: nothing is compiled or run.
- `stepdoc:check` fails the build on undocumented steps and parameters, duplicate steps,
  steps that no feature file uses, and sources that cannot be read.
- `stepdoc:help` lists the goals and their settings.
- `@StepDoc` adds descriptions and example values that Javadoc cannot express.
- Step annotations are recognised in every Gherkin language.
- Sources are read in the encoding of the project (`project.build.sourceEncoding`), UTF-8 when
  it sets none; `encoding` overrides it.
