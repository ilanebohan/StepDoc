# StepDoc

[![CI](https://github.com/ilanebohan/StepDoc/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/ilanebohan/StepDoc/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.exodius-software.stepdoc/stepdoc-maven-plugin)](https://central.sonatype.com/artifact/com.exodius-software.stepdoc/stepdoc-maven-plugin)
[![Documentation](https://img.shields.io/badge/docs-technical%20guide-blue)](https://exodius-software.atlassian.net/wiki/external/YjYzNGY0OTA4NDI5NGJiYTgyOTMzNWE1NTYwMmIwYzQ)
[![Live example](https://img.shields.io/badge/live%20example-bookshop%20catalog-blue)](https://exodius-software.atlassian.net/wiki/external/N2ZjM2FlMmQ5MzE1NGRjOGE3ZmI5ZTg0MmRjNzcwZTM)

StepDoc turns your Cucumber step definitions into a searchable catalog, and checks
that every step is documented.

New here? The [user guide](docs/user-guide.md) covers everything, step by step.
On Confluence: the [technical guide](https://exodius-software.atlassian.net/wiki/external/YjYzNGY0OTA4NDI5NGJiYTgyOTMzNWE1NTYwMmIwYzQ), and a [live example](https://exodius-software.atlassian.net/wiki/external/N2ZjM2FlMmQ5MzE1NGRjOGE3ZmI5ZTg0MmRjNzcwZTM) of a published catalog.

## How it works

1. StepDoc reads your step definition sources (`src/test/java` by default).
   Nothing is compiled and no test is run. Step annotations of every Gherkin language are
   recognised (`io.cucumber.java.en`, `io.cucumber.java.de`, ...), and so are steps written
   as lambdas (`cucumber-java8`).
2. Each step is described by its Javadoc. `@StepDoc` is optional, for example values.
   A step marked `@Deprecated` (or `@deprecated` in its Javadoc) is shown as deprecated, with its reason.
3. `stepdoc:generate` writes the catalog in Markdown and HTML.
   `stepdoc:check` fails the build when a step is not documented, or not used by any feature file.

```java
/**
 * Adds copies of a book to the cart.
 *
 * @param quantity number of copies
 * @param title    book title, as shown in the catalog
 */
@StepDoc(params = {
        @StepDoc.Param(description = "Number of copies", examples = {"1", "3"}),
        @StepDoc.Param(description = "Book title", examples = "Dune")
})
@When("I add {int} copies of {string}")
public void addCopies(int quantity, String title) { ... }
```

becomes

| Keyword | Step | Description | Parameters |
| --- | --- | --- | --- |
| When | `I add {int} copies of {string}` | Adds copies of a book to the cart. | **quantity** `{int}` Number of copies (e.g. `1`, `3`)<br>**title** `{string}` Book title (e.g. `Dune`) |

The HTML page has the same content, a search box and a dark mode.

## Installation

Requires Java 17+ and Maven 3.9+.

StepDoc is on Maven Central. Add the plugin to the `pom.xml` of your test project:

```xml
<plugin>
    <groupId>com.exodius-software.stepdoc</groupId>
    <artifactId>stepdoc-maven-plugin</artifactId>
    <version>0.4.0</version>
</plugin>
```

To use `@StepDoc`, add the annotations too. It only exists in your sources, so the `test` scope is enough:

```xml
<dependency>
    <groupId>com.exodius-software.stepdoc</groupId>
    <artifactId>stepdoc-annotations</artifactId>
    <version>0.4.0</version>
    <scope>test</scope>
</dependency>
```

## Usage

```shell
mvn stepdoc:generate   # writes target/stepdoc/steps.md and steps.html
mvn stepdoc:check      # fails the build if a step is undocumented, duplicated, unused, undefined, ambiguous or deprecated but used
mvn stepdoc:publish    # publishes the catalog to a Confluence page, Cloud or Data Center (never bound to a phase)
```

To run both on every build, add an execution to the plugin:

```xml
<executions>
    <execution>
        <goals>
            <goal>generate</goal>
            <goal>check</goal>
        </goals>
    </execution>
</executions>
```

## Configuration

Everything has a default. Set what you need in `<configuration>`, or on the command line
with `-Dstepdoc.<setting>=<value>`, e.g. `-Dstepdoc.formats=html`.

The [user guide](docs/user-guide.md) explains each setting, each rule and each message in detail.

**All goals**

| Setting | Default | |
|---|---|---|
| `sourceDirectory` | `src/test/java` | Where the step definitions are |
| `sourceDirectories` | none | Several directories instead of one, comma-separated, for steps kept in more than one place |
| `encoding` | `project.build.sourceEncoding`, else UTF-8 | Encoding of the step definition sources |
| `skip` | `false` | Skips StepDoc |

**`generate`**

| Setting | Default | |
|---|---|---|
| `formats` | `markdown,html` | Any of `markdown`, `html`, `confluence`, `json`, comma-separated |
| `title` | `Step catalog` | Document title |
| `groupBy` | `class` | One section per `class`, or per `keyword` (Given, When, Then...) |
| `outputDirectory` | `target/stepdoc` | Where files are written |
| `fileName` | `steps` | File name, without extension |
| `showSourceLocation` | `true` | Adds the file and line of each step |
| `showProblems` | `true` | Lists what could not be documented |
| `showUsage` | `true` | Shows where the `.feature` files use each step, and which steps they never use |
| `featureDirectories` | `src/test/resources` | Where the `.feature` files are, for `showUsage` |
| `htmlStylesheet` | | CSS file added to the HTML page |

**`check`**

| Setting | Default | |
|---|---|---|
| `rules` | all | Rules to apply, comma-separated (see below) |
| `featureDirectories` | `src/test/resources` | Where the `.feature` files are, for the `unused-step`, `undefined-step`, `ambiguous-step` and `deprecated-step-used` rules. Several directories can be given, comma-separated; they are searched recursively |
| `failOnViolation` | `true` | `false` only prints warnings |

| Rule | Fails when |
|---|---|
| `undocumented-step` | A step has no description |
| `undocumented-parameter` | A parameter has no description |
| `duplicate-step` | Two steps have the same text, which Cucumber refuses to run |
| `unused-step` | No `.feature` file uses the step |
| `undefined-step` | A step of a `.feature` file has no step definition |
| `ambiguous-step` | A step of a `.feature` file matches several step definitions |
| `deprecated-step-used` | A step of a `.feature` file uses a deprecated step |
| `source-problem` | A file cannot be read, or a step and its method disagree on parameters |

**`publish`**

| Setting | Default | |
|---|---|---|
| `confluence` | required | `baseUrl`, `spaceKey`, `title`, and optionally `type` (`cloud` or `data-center`), `parentTitle` (only used to create the page) and `pageId` |
| `dryRun` | `false` | Writes the page body to `outputDirectory` without calling Confluence. On the command line: `-Dstepdoc.publish.dryRun` |
| `groupBy`, `showSourceLocation`, `showProblems`, `showUsage`, `featureDirectories` | as for `generate` | |

The account comes from environment variables, never from the pom: `STEPDOC_CONFLUENCE_USER`
(its email) and `STEPDOC_CONFLUENCE_TOKEN` (an Atlassian API token) for Cloud, a personal access
token in `STEPDOC_CONFLUENCE_TOKEN` for Data Center.

`unused-step`, `undefined-step`, `ambiguous-step` and `deprecated-step-used` match the steps of your feature files
against your step definitions the way Cucumber does: any Gherkin language, scenario outlines
with their example values, Cucumber Expressions and regular expressions. If they find no
feature file, or cannot parse one, they print a warning and report nothing rather than
accusing the wrong step.

## Try it

`examples/bookshop` is a small fake test project in this repository. After `./mvnw install`
at the root, run from that folder:

```shell
../../mvnw stepdoc:generate stepdoc:check
```

`check` fails on purpose: the example contains undocumented, unused, undefined, ambiguous
and broken steps.

The catalog of this example, published to Confluence, is online: [Bookshop step catalog](https://exodius-software.atlassian.net/wiki/external/N2ZjM2FlMmQ5MzE1NGRjOGE3ZmI5ZTg0MmRjNzcwZTM).

## Contributing

Contributions are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md). Changes are listed in the
[changelog](CHANGELOG.md), and security issues go through the [security policy](SECURITY.md).

## License

[MIT](LICENSE)
