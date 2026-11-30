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

This compiles the code, runs [Checkstyle](src/checkstyle/checkstyle.xml), runs the unit and integration tests, and
generates the reference documentation into `target/generated-docs`.

The integration tests start a real Apache Cassandra, so the first run downloads it into `~/.embedded-cassandra`.

## Pull Request Checklist

- Branch from `master` and, if needed, rebase onto the current `master` before submitting.
- Keep commits small and focused, with a clear commit message.
- Add tests for the fixed bug or the new feature.
- Make sure `./mvnw clean verify` passes.
- Follow the existing code style (enforced by Checkstyle):
    - indent with tabs;
    - every source file starts with the Apache license header
      (`Copyright 2020-present the original author or authors.`);
    - public types have Javadoc with an `@author` tag, and public API methods are documented;
    - imports are ordered: `java.*`, `javax.*`, others, then `com.github.nosan.*`.
- Update the documentation when behavior changes:
    - the reference documentation lives in [`src/docs/asciidoc`](src/docs/asciidoc);
    - code snippets are included from [`src/test/java/examples`](src/test/java/examples), so they are always compiled.
