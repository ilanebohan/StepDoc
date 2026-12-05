# StepDoc user guide

Everything you need to use StepDoc on a project: what it is for, how to document your steps,
how to generate the catalog, how to check it in your build, and what each message means.

- [Why StepDoc](#why-stepdoc)
- [How it works](#how-it-works)
- [Install](#install)
- [Document your steps](#document-your-steps)
- [Generate the catalog](#generate-the-catalog)
- [Check the documentation](#check-the-documentation)
- [Publish to Confluence](#publish-to-confluence)
- [Settings shared by all goals](#settings-shared-by-all-goals)
- [Messages and how to fix them](#messages-and-how-to-fix-them)
- [Limits](#limits)

## Why StepDoc

A Cucumber test suite that grows ends up with hundreds of step definitions. Nobody knows them
all, so people write a new step instead of reusing one, guess what a parameter expects, and
leave behind steps that no scenario uses any more.

StepDoc gives the team two things:

- **A catalog**: every step, what it does and what each parameter expects, with examples,
  as a Markdown file and a searchable HTML page.
- **A check** that runs in the build and fails when a step is not documented, is defined
  twice, or is no longer used by any feature file.

## How it works

1. StepDoc reads the **source files** of your step definitions, as text.
2. It finds every method that carries a Cucumber step annotation (`@Given`, `@When`, `@Then`
   and their equivalents in every Gherkin language), and every step written as a lambda.
3. It takes the documentation of each step from its Javadoc, and from the optional `@StepDoc`
   annotation.
4. `stepdoc:generate` writes the catalog; `stepdoc:check` applies the documentation rules.

What this means for you:

- **Nothing is compiled or run.** StepDoc works on a project that does not build, and never
  starts your tests or your application.
- **Nothing leaves your machine.** No network call, no external service.
- **Same sources, same result.** The catalog contains no date and no machine-specific path:
  it only changes when your steps change, so you can commit it or compare two versions.

## Install

You need Java 17 or newer to run Maven, and Maven 3.9 or newer. The Java version your own
project targets does not matter.

StepDoc is on Maven Central. Declare the plugin in the `pom.xml` of the module that contains
your step definitions:

```xml
<plugin>
    <groupId>com.exodius-software.stepdoc</groupId>
    <artifactId>stepdoc-maven-plugin</artifactId>
    <version>0.4.0</version>
</plugin>
```

To use the `@StepDoc` annotation, also add its library. The annotation only exists in your
sources, so it adds nothing to what you ship:

```xml
<dependency>
    <groupId>com.exodius-software.stepdoc</groupId>
    <artifactId>stepdoc-annotations</artifactId>
    <version>0.4.0</version>
    <scope>test</scope>
</dependency>
```

## Document your steps

### With Javadoc

You probably have nothing to change: StepDoc reads the Javadoc you already write.

```java
/**
 * Adds copies of a book to the cart. The cart is created if needed.
 *
 * @param quantity number of copies, at least 1
 * @param title    book title, exactly as shown in the catalog
 */
@When("I add {int} copies of {string}")
public void addCopies(int quantity, String title) { ... }
```

- The text before the tags is the **description of the step**.
- Each `@param` describes the **parameter of the same name**.

Keep the Javadoc simple. `{@code x}` and `{@link Type label}` become plain text, a blank line
or `<p>` separates paragraphs, and other HTML tags are shown as they are written.

### With `@StepDoc`

`@StepDoc` is optional. Use it for what Javadoc cannot express well: **example values**.

```java
@StepDoc(params = {
        @StepDoc.Param(description = "Number of copies, at least 1", examples = {"1", "3"}),
        @StepDoc.Param(description = "Book title, as shown in the catalog", examples = "Dune")
})
@When("I add {int} copies of {string}")
public void addCopies(int quantity, String title) { ... }
```

- `params` follows the **order of the method parameters**. A data table or doc string, always
  the last parameter, is documented the same way.
- `value` can hold the description of the step: `@StepDoc("Adds copies of a book")`.
- When Javadoc and `@StepDoc` both describe something, `@StepDoc` wins. A parameter whose
  `@StepDoc` description is empty (`description = ""`) keeps its Javadoc description, so you
  can add examples without repeating the text.

### Steps written as lambdas

With `cucumber-java8`, a step is a call made by a class that implements `En`, or the interface
of another language. A lambda can carry neither Javadoc nor `@StepDoc`, so StepDoc reads the
**block comment written just above the call**, with the syntax of Javadoc:

```java
public class CartSteps implements En {

    public CartSteps() {
        /*
         * Adds copies of a book to the cart. The cart is created if needed.
         *
         * @param quantity number of copies, at least 1
         * @param title    book title, exactly as shown in the catalog
         */
        When("I add {int} copies of {string}", (Integer quantity, String title) -> { ... });
    }
}
```

- `/* ... */` and `/** ... */` are both read. Prefer `/* ... */`: since Java 23 the compiler
  can warn about a `/** ... */` comment that is not placed on a declaration. A `//` comment is
  not read.
- Each `@param` describes the **lambda parameter of the same name**. A step given a method
  reference (`this::addCopies`) is listed, but its parameters have no name and cannot be
  documented: write a lambda.
- The class must implement the interface **itself**. Steps of a class that only inherits it
  from a parent class are not found.
- Example values need `@StepDoc`, so they are not available for these steps.
### Deprecated steps

Mark a step you want people to stop using as you would any Java method. The catalog shows it
with a "Deprecated" badge, its reason and what the annotation says:

```java
/**
 * Empties the cart.
 *
 * @deprecated use "the cart is reset" instead
 */
@Deprecated(since = "0.3", forRemoval = true)
@Given("an empty cart")
public void emptyCart() { ... }
```

- `@Deprecated` alone, or the Javadoc `@deprecated` tag alone, is enough. The tag gives the
  reason; `since` and `forRemoval` of the annotation are shown when given.
- `@Deprecated` on the class deprecates every step of the class. A step that is deprecated
  itself shows its own reason.
- A step written as a lambda can only be deprecated through its class.
- `@Deprecated` is recognised by name: if your file imports another annotation called
  `Deprecated`, it is ignored.

`stepdoc:check` then reports every line of a `.feature` file that still uses a deprecated step
(rule `deprecated-step-used`, see [Rules](#rules)).

### What StepDoc recognises

| In your code | In the catalog |
|---|---|
| A step annotation of any Gherkin language, imported by name, through `.*` or written fully qualified | One entry, under its keyword |
| Several step annotations on one method | One entry per annotation, sharing the documentation |
| A step written as a lambda (`cucumber-java8`): `When("I pay", () -> ...)` in a class that implements `En` or the interface of another language | One entry, under its keyword |
| A constant as step text: `@When(Phrases.ADD)` | Read like a text in quotes, when the constant is declared in the scanned sources |
| A Cucumber Expression: `I add {int} copies of {string}` | Each parameter with its type: `{int}`, `{string}`, `{}`, or your own `{color}` |
| A regular expression: `^I pay by (card\|cash)$` | Each capturing group, with the Java type of the method parameter |
| A data table or a doc string as last parameter | A parameter marked `data table` or `doc string` |
| A parameter type of yours: `@ParameterType("red\|blue")` on a method `color`, or `ParameterType("color", "red\|blue", ...)` with `cucumber-java8` | Listed under "Parameter types" with its Javadoc, or the block comment above the call; each `{color}` parameter shows what it matches |

Hooks (`@Before`, `@After`) and annotations of other libraries are ignored.

### Tips for useful descriptions

- Say what the step does **for the person writing a scenario**, not how the code does it.
- For a parameter, say what values are accepted: a unit, a format, a list of choices.
- Give examples for anything that is not obvious. A tester copies an example faster than
  they read a sentence.

## Generate the catalog

```shell
mvn stepdoc:generate
```

This writes `target/stepdoc/steps.md` and `target/stepdoc/steps.html`. A step looks like this:

| Keyword | Step | Description | Parameters | Source |
| --- | --- | --- | --- | --- |
| When | `I add {int} copies of {string}` | Adds copies of a catalog book to the cart. The cart is created if needed. | **quantity** `{int}` Number of copies, at least 1 (e.g. `1`, `3`)<br>**title** `{string}` Book title, exactly as shown in the catalog (e.g. `Dune`, `Neuromancer`) | `bookshop/steps/CartSteps.java:26` |

- The **Markdown** file uses plain tables that GitHub and GitLab display as they are.
- The **HTML** page is a single file with no external resource: open it locally, attach it to
  a build, or publish it anywhere. It has a filter box and follows the light or dark theme of
  the reader.
- The **Confluence** file (`steps.confluence.xml`) is the body of a Confluence page in storage
  format, the format of the Confluence REST API. It starts with a notice saying the page is
  generated, and leaves the title out, since Confluence shows the page title itself.
- The **JSON** file (`steps.json`) is the catalog as data, for your own tools: every step in
  source order with its parameters, the parameter types and the problems. Layout settings
  (`title`, `groupBy`, `showSourceLocation`, `showProblems`) do not apply to it. Its
  `formatVersion` field changes if a field is ever removed or changes meaning.
- With **usage** shown (the default), each step says how many lines of your `.feature` files
  use it and in which files, and a step that no feature uses is marked "Not used". One use is one
  step line: a line of a `Background` or of a `Scenario Outline` counts once, however many
  scenarios or examples run it. The summary adds how many steps are not used. When no feature
  file is found, or one cannot be parsed, the documents say nothing about usage and the build
  log says why: StepDoc never calls a step unused on a guess. In JSON, a step then has no
  `usage` field.
- When StepDoc could not document something, such as a file it could not read, every format lists it in
  a **Problems** section at the end. `generate` never fails the build for that: failing is
  the job of `check`.

| Setting | Default | |
|---|---|---|
| `formats` | `markdown,html` | What to write, comma-separated: `markdown`, `html`, `confluence`, `json` |
| `title` | `Step catalog` | Title of the document |
| `groupBy` | `class` | `class`: one section per step class, steps ordered Given, When, Then.<br>`keyword`: one section per keyword, steps in source order |
| `outputDirectory` | `target/stepdoc` | Where the files are written |
| `fileName` | `steps` | File name, without extension |
| `showSourceLocation` | `true` | Shows the file and line of each step |
| `showProblems` | `true` | Shows the Problems section |
| `showUsage` | `true` | Shows where the `.feature` files use each step. `false` skips reading them |
| `featureDirectories` | `src/test/resources` | Directories that hold your `.feature` files, comma-separated, searched recursively |
| `htmlStylesheet` | | A CSS file of yours, added after the default styles of the HTML page |

Set them in the plugin configuration, or on the command line with `-Dstepdoc.<setting>`:

```xml
<plugin>
    <groupId>com.exodius-software.stepdoc</groupId>
    <artifactId>stepdoc-maven-plugin</artifactId>
    <version>0.4.0</version>
    <configuration>
        <title>Bookshop steps</title>
        <formats>html</formats>
        <groupBy>keyword</groupBy>
    </configuration>
</plugin>
```

```shell
mvn stepdoc:generate -Dstepdoc.formats=markdown -Dstepdoc.showSourceLocation=false
```

## Check the documentation

```shell
mvn stepdoc:check
```

`check` prints one line per issue, with the rule, the file and the line, then fails the build.
On the example project of this repository:

```
[ERROR] [deprecated-step-used] bookshop/cart.feature:11 Uses step "a cart with these books:", which is deprecated: add the books one by one with "I add {int} copies of {string}"
[ERROR] [ambiguous-step] bookshop/cart.feature:15 Step "I pay by card" matches 2 step definitions: "^I pay by (card|cash)$" at bookshop/steps/CheckoutSteps.java:12, "I pay by card" at bookshop/steps/CheckoutSteps.java:31
[ERROR] [undefined-step] bookshop/cart.feature:22 Step "I apply the coupon "WELCOME"" has no step definition
[ERROR] [undocumented-parameter] bookshop/steps/CartSteps.java:42 Parameter 'total' of step "the cart total is {double} euros" has no description
[ERROR] [undocumented-step] bookshop/steps/CartSteps.java:46 Step "the cart is empty" has no description
[ERROR] [unused-step] bookshop/steps/CartSteps.java:46 Step "the cart is empty" is not used by any feature file
[ERROR] [unused-step] bookshop/steps/CheckoutSteps.java:26 Step "my order number is {int}" is not used by any feature file
[ERROR] [source-problem] bookshop/steps/CheckoutSteps.java:26 Step "my order number is {int}" has 1 parameter(s) but method orderNumber takes 0
[ERROR] BUILD FAILURE
[ERROR] Failed to execute goal ... StepDoc: 8 violation(s), 9 step(s) checked against 8 rule(s)
```

### Rules

| Rule | Reported when | How to fix |
|---|---|---|
| `undocumented-step` | A step has no description | Add a Javadoc summary, or `@StepDoc("...")` |
| `undocumented-parameter` | A parameter has no description, data tables and doc strings included | Add its `@param`, or a `@StepDoc.Param` |
| `duplicate-step` | Two methods have the same step text. Cucumber refuses to run such steps, whatever their keywords | Keep one of the two |
| `unused-step` | No `.feature` file uses the step | Delete the step, or write the scenario it was made for |
| `undefined-step` | A step of a `.feature` file has no step definition. Reported once per step text, where it first appears | Write the step definition, or fix the wording of the step |
| `ambiguous-step` | A step of a `.feature` file matches several step definitions. Cucumber refuses to run such a step | Keep one definition, or make their texts more precise |
| `deprecated-step-used` | A step of a `.feature` file uses a [deprecated step](#deprecated-steps). Reported on every line that uses it, with the reason of the deprecation | Rewrite the line with the step the reason points to, then delete the deprecated step once nothing uses it |
| `source-problem` | StepDoc could not read or understand something (see [Messages](#messages-and-how-to-fix-them)) | Depends on the message |

### Settings

| Setting | Default | |
|---|---|---|
| `rules` | all | Rules to apply, comma-separated. Empty means all of them, including rules added by future versions |
| `featureDirectories` | `src/test/resources` | Directories that hold your `.feature` files, comma-separated, searched recursively. Only used by `unused-step`, `undefined-step`, `ambiguous-step` and `deprecated-step-used` |
| `failOnViolation` | `true` | `false` prints the issues as warnings and lets the build pass |

### How feature files are read

`unused-step`, `undefined-step`, `ambiguous-step` and `deprecated-step-used` come from one comparison. StepDoc reads
your feature files and matches every step of every scenario against your step definitions,
the way Cucumber does when it runs them:

- feature files in any Gherkin language (`# language: de`);
- steps of a `Background`, and steps of a `Scenario Outline` with the values of each example row;
- Cucumber Expressions and regular expressions.

It prefers saying nothing to being wrong:

- If it finds **no feature file**, or **cannot parse one**, these rules are skipped and a
  warning says why. Check `featureDirectories` if your features are not in `src/test/resources`.
- A step that uses a **parameter type of your own** (`{color}`) is matched with the regular
  expression of its `@ParameterType`. When StepDoc cannot find that declaration (a type
  registered in code, or coming from a dependency), the step is considered used as soon as the
  rest of its text matches a scenario step. Such a guess never makes a step ambiguous.
- Two step definitions with **the same text** are a `duplicate-step`, not an ambiguity.

`undefined-step` can only know the step definitions StepDoc reads. A step implemented
somewhere else (another module, a dependency), or by a step definition reported as
a `source-problem`, looks undefined. Fix the source problems first. For steps kept in another
module, add its sources with [`sourceDirectories`](#settings-shared-by-both-goals); for steps
that come from a dependency, leave `undefined-step` out of `rules`.

### Run it on every build

Bind the goals to your build, so the catalog is always up to date and the rules always hold:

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

`generate` then runs before the tests are compiled and `check` during `mvn verify`.

### Adopt it step by step

On an existing project, the first `check` usually reports a lot. A way to get there:

1. Start with `failOnViolation` set to `false`: the build passes and you see the list.
2. Turn on the rules that find real errors first, for example
   `<rules>duplicate-step,ambiguous-step,source-problem</rules>`, and let them fail the build.
3. Add `undocumented-step`, then `undocumented-parameter`, as the team documents its steps.
4. Finish with `unused-step` and `undefined-step`, once you have agreed on what to do with
   unused steps and with scenarios written ahead of their steps.

## Publish to Confluence

`stepdoc:publish` sends the catalog to one page of Confluence, Cloud or Data Center: it creates the page the
first time, replaces its content when your steps change, and does nothing when they did not, so
running it from every CI build adds no empty versions. It is bound to no phase: a build only
publishes when you ask for it.

```xml
<configuration>
    <confluence>
        <baseUrl>https://bookshop.atlassian.net/wiki</baseUrl>
        <spaceKey>BOOK</spaceKey>
        <title>Bookshop step catalog</title>
        <parentTitle>Test documentation</parentTitle>
    </confluence>
</configuration>
```

```shell
export STEPDOC_CONFLUENCE_USER=ana@bookshop.test
export STEPDOC_CONFLUENCE_TOKEN=<an API token of that account>
mvn stepdoc:publish
mvn stepdoc:publish -Dstepdoc.publish.dryRun=true   # writes target/stepdoc/steps.confluence.xml, sends nothing
```

Create the token in the security settings of your Atlassian account. It never goes in the
pom: StepDoc only reads it from the environment, and never prints it.

| Setting | Default | |
|---|---|---|
| `confluence` / `type` | `cloud` | `cloud`, or `data-center` for a Confluence your company hosts (Data Center or Server) |
| `confluence` / `baseUrl` | required | Your site: with `/wiki` on Cloud, with its context path if it has one on Data Center (`https://wiki.bookshop.test/confluence`). HTTPS only, except `http://localhost` for a test site |
| `confluence` / `spaceKey` | required | Key of the space |
| `confluence` / `title` | required | Title of the page. StepDoc finds the page by this exact title in the space |
| `confluence` / `parentTitle` | root of the space | Page to create it under. Only used when the page is created: StepDoc never moves a page |
| `confluence` / `pageId` | | Id of the page, see below |
| `dryRun` | `false` | Writes the page body to `outputDirectory` and says where it would go, without calling Confluence or needing a token. On the command line it is `-Dstepdoc.publish.dryRun`, not `-Dstepdoc.dryRun` |
| `groupBy`, `showSourceLocation`, `showProblems`, `showUsage`, `featureDirectories` | as for `generate` | |

**StepDoc only overwrites its own pages.** Each page it publishes carries a hidden marker (a
content property named `stepdoc-fingerprint`). If a page with your title exists but has no
marker, someone else wrote it: StepDoc stops and leaves it untouched. To publish over it
anyway, or to keep publishing to a page that was renamed, give its id in `pageId` (the number
in the address of the page).

The page starts with a notice saying it is generated. Changes made by hand are lost at the next
publication, but Confluence keeps them in the page history.

### Confluence Data Center

> **Experimental.** Data Center support follows the documented REST API but has not yet been
> tried on a real Data Center site. Try it with `dryRun`, then on a test space, and
> [open an issue](https://github.com/ilanebohan/StepDoc/issues) if something goes wrong.

For a Confluence hosted by your company, set `<type>data-center</type>` and sign in with a
personal access token, created from your Confluence profile (Personal Access Tokens,
Confluence 7.9 or later):

```xml
<confluence>
    <type>data-center</type>
    <baseUrl>https://wiki.bookshop.test</baseUrl>
    <spaceKey>BOOK</spaceKey>
    <title>Bookshop step catalog</title>
</confluence>
```

```shell
export STEPDOC_CONFLUENCE_TOKEN=<your personal access token>
mvn stepdoc:publish
```

Leave `STEPDOC_CONFLUENCE_USER` unset: the token alone is sent as a bearer token. On an older
Confluence without personal access tokens, set `STEPDOC_CONFLUENCE_USER` to your user name and
`STEPDOC_CONFLUENCE_TOKEN` to your password.

Behind a company network, StepDoc uses the proxy and the certificates of the Java that runs
Maven. If publishing fails with a connection or certificate error:

- **Proxy**: pass it to Java, for example in `.mvn/jvm.config` or `MAVEN_OPTS`:
  `-Dhttps.proxyHost=proxy.bookshop.test -Dhttps.proxyPort=8080 -Dhttp.nonProxyHosts=*.bookshop.test`.
  The `<proxies>` of `settings.xml` only apply to downloads made by Maven itself.
- **Company certificate**: when Confluence uses a certificate signed by your company, add that
  authority to a truststore and point Java to it:
  `-Djavax.net.ssl.trustStore=/path/to/truststore.jks -Djavax.net.ssl.trustStorePassword=...`.

Publishing stops the build with a message when the token is refused (401), the account cannot
see or edit the space (403), the space or the parent page does not exist, several pages have
the same title, or the page changed during the publication (409, run it again). Rate limits and
server errors are retried three times.

## Settings shared by all goals

| Setting | Default | |
|---|---|---|
| `sourceDirectory` | `src/test/java` | Where your step definitions are, searched recursively |
| `sourceDirectories` | none | Several directories instead of one, comma-separated. When set, `sourceDirectory` is not used |
| `encoding` | `project.build.sourceEncoding` | Encoding of your step definition sources and of `htmlStylesheet`. UTF-8 if the project sets none, on every machine |
| `skip` | `false` | Skips StepDoc, for example with `-Dstepdoc.skip` |

`mvn stepdoc:help -Ddetail` prints every goal and setting on the command line.

Feature files do not use `encoding`. They follow the rule of Gherkin: UTF-8, unless the file
starts with a comment such as `# encoding: iso-8859-1`.

In a multi-module project, declare the plugin in each module that holds step definitions.
By default StepDoc documents the sources of the module it runs in. If the feature files live
in another module, point `featureDirectories` at it, for example
`../acceptance-tests/src/test/resources`.

When a module also uses **steps kept in another module**, list both source directories.
StepDoc then reads them as one set of sources: the catalog holds all their steps, a constant
of one can be used by the other, and `undefined-step` knows every step.

```xml
<configuration>
    <sourceDirectories>src/test/java,../shared-steps/src/test/java</sourceDirectories>
</configuration>
```

A relative path starts from the directory of the module. A directory that does not exist is
skipped with a warning. Steps that come from a dependency, with no sources in your build,
stay out of reach.

If no source directory exists, StepDoc says so and does nothing.
## Messages and how to fix them

Problems found in your sources appear in the Problems section of the catalog, as warnings of
`generate`, and as `source-problem` issues of `check`. The last three of this table only come
from `check`, the only goal that reads feature files.

| Message | Meaning | What to do |
|---|---|---|
| `File could not be parsed, it was skipped: ...` | The Java file has a syntax error | Fix the file; its steps are missing from the catalog until then |
| `File is not valid UTF-8, it was skipped` | The file is not written in the encoding StepDoc reads, named in the message | Convert the file, or set `encoding` (or `project.build.sourceEncoding`) to the encoding of your sources |
| `Step expression of ... cannot be read from the scanned sources, the step was skipped` | The step text of the named method or lambda is a constant declared outside the scanned directories (a dependency, another module), or a computed value | Write the text in the annotation or the call, or declare the constant in the scanned sources |
| `Step "..." has 1 parameter(s) but ... takes 0` | The step text and the named method or lambda do not have the same number of parameters. Cucumber will fail on this step | Fix the expression, or the method or lambda |
| `@StepDoc documents 2 parameter(s) but method ... takes 1` | `@StepDoc` describes more parameters than the method has | Remove the extra `@StepDoc.Param` |
| `Parameter type '...' cannot be read from the scanned sources, it was ignored` | The regular expression of a parameter type, or its name in a `ParameterType(...)` call, is a constant declared outside the scanned directories, or a computed value | Write it in the annotation or the call, or declare the constant in the scanned sources |
| `Parameter type '...' has an invalid regular expression (...), it was ignored` | The regular expression does not compile. Cucumber will fail on it too | Fix the expression |
| `Parameter type '...' cannot be used: ...` | Cucumber refuses this declaration, for instance a name declared twice or the name of a built-in type | Rename or remove one of the declarations |
| `Feature file could not be parsed: ...` | A `.feature` file is not valid Gherkin | Fix the file; the rules that read feature files are skipped until then |
| `Step "..." cannot be matched against feature files: ...` | The step text is not a valid Cucumber Expression or regular expression | Fix the expression; the message gives the column |

Messages of `generate` and `publish` about usage:

| Message | What to do |
|---|---|
| `StepDoc: usage not shown: no .feature file found in [...]` | Set `featureDirectories`, or `showUsage` to `false` if this module has no feature file |
| `StepDoc: usage not shown: some feature files could not be parsed` | Fix the files reported just above |

Warnings of `check`, printed for each rule that reads feature files (`unused-step`,
`undefined-step`, `ambiguous-step`, `deprecated-step-used`):

| Message | What to do |
|---|---|
| `Rule unused-step was skipped: no .feature file found in [...]` | Set `featureDirectories`, or remove these rules from `rules` if this module has no feature file |
| `Rule unused-step was skipped: some feature files could not be parsed` | Fix the files reported just above as `source-problem` |

Configuration errors stop the build at once and say which setting is wrong, for example
`Unknown format 'pdf', expected one of: markdown, html, confluence, json` or
`htmlStylesheet points to .../style.css, which does not exist`.

## Limits

- **Constants declared outside the scanned sources** (a dependency, or a module that is not
  listed in `sourceDirectories`) have no value for StepDoc: a step whose text is such a
  constant is reported and skipped.
- **Steps written as lambdas** are only found in a class that implements the `cucumber-java8`
  interface itself, and a method reference given in place of a lambda has unnamed parameters.
- **Parameter types that are not declared in the scanned sources**, with `@ParameterType` or
  a `ParameterType(...)` call of `cucumber-java8` (registered another way, or coming from a
  dependency), are shown by name only, and assumed to match anything.
- **Keywords added by a Cucumber newer than StepDoc** are not classified as Given, When or
  Then when imported by name, and not detected behind a `.*` import, until StepDoc is updated.
- **Only Java sources** are read: step definitions written in Kotlin, Scala or Groovy are not
  supported.
- **A step written as a lambda** can only be deprecated through `@Deprecated` on its class.
