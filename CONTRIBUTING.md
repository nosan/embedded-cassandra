# Contributing to Embedded Cassandra

Embedded Cassandra is released under the [Apache License 2.0](LICENSE) and welcomes contributions from everyone.
Contributions are made in the form of GitHub pull requests.

By participating in this project, you agree to abide by its [Code of Conduct](CODE_OF_CONDUCT.md).

## Reporting Issues

Before opening an issue, please search the [existing issues](https://github.com/nosan/embedded-cassandra/issues).
A good bug report includes:

- the Embedded Cassandra, Apache Cassandra and Java versions, and the operating system;
- a minimal code snippet that reproduces the problem;
- the full exception and the relevant part of Cassandra's output (or `logs/system.log` from the working directory).

Questions are best asked on [Stack Overflow](https://stackoverflow.com/questions/tagged/embedded-cassandra) with the
`embedded-cassandra` tag.

## Building

You need `JDK 11` or newer. The project is built with the Maven Wrapper:

```bash
./mvnw clean verify
```

This checks the formatting and [Checkstyle](src/checkstyle/checkstyle.xml) rules, compiles the code, runs the unit and
integration tests, and generates the reference documentation into `embedded-cassandra-docs/target/generated-docs`.

The project consists of these modules:

| Module | Published | Contents |
|---|---|---|
| [`embedded-cassandra`](embedded-cassandra) | yes | The library. |
| [`embedded-cassandra-junit-jupiter`](embedded-cassandra-junit-jupiter) | yes | The JUnit Jupiter extension. |
| [`embedded-cassandra-docs`](embedded-cassandra-docs) | no | The reference documentation. |

The parent `pom.xml` holds the shared configuration: dependency and plugin versions, formatting, Checkstyle, and
publishing.

The integration tests start a real Apache Cassandra, so the first run downloads it into `~/.embedded-cassandra`.

## Code Formatting

The source code is formatted with [Spring Java Format](https://github.com/spring-io/spring-javaformat), and the build
fails if a file is not formatted. To format all files, run:

```bash
./mvnw spring-javaformat:apply
```

Spring Java Format also provides plugins for
[IntelliJ IDEA](https://github.com/spring-io/spring-javaformat#intellij-idea) and
[Eclipse](https://github.com/spring-io/spring-javaformat#eclipse) that apply the same formatting when you reformat code
in the IDE.

## Pull Request Checklist

- Branch from `master` and, if needed, rebase onto the current `master` before submitting.
- Keep commits small and focused, with a clear commit message.
- Add tests for the fixed bug or the new feature.
- Make sure `./mvnw clean verify` passes.
- Run `./mvnw spring-javaformat:apply` before committing.
- Follow the existing code style (enforced by Spring Java Format and Checkstyle):
    - indent with tabs;
    - every source file starts with the Apache license header
      (`Copyright <year>-present the original author or authors.`, where `<year>` is the year the file was
      created, e.g. `2020-present`);
    - public types have Javadoc with an `@author` tag, and public API methods are documented;
    - imports are ordered: `java.*`, `javax.*`, others, then `com.github.nosan.*`.
- Update the documentation when behavior changes:
    - the reference documentation lives in
      [`embedded-cassandra-docs/src/docs/asciidoc`](embedded-cassandra-docs/src/docs/asciidoc);
    - code snippets are included from
      [`embedded-cassandra/src/test/java/examples`](embedded-cassandra/src/test/java/examples) and from the tests of
      [`embedded-cassandra-junit-jupiter`](embedded-cassandra-junit-jupiter/src/test/java), so they are always
      compiled, and the documentation build fails if an included file or tag is missing.
