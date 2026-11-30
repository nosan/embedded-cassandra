Embedded Cassandra
==================
[![Build](https://github.com/nosan/embedded-cassandra/actions/workflows/build.yml/badge.svg?branch=master)](https://github.com/nosan/embedded-cassandra/actions/workflows/build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.github.nosan/embedded-cassandra)](https://central.sonatype.com/artifact/com.github.nosan/embedded-cassandra)

Embedded Cassandra provides an easy way to start and stop [Apache Cassandra](https://cassandra.apache.org) from Java
code — ideal for integration tests.

It runs the **real** Apache Cassandra distribution in a separate process and takes care of the tedious parts:

- downloads the requested Cassandra version (once, then reuses it from `~/.embedded-cassandra`);
- gives every instance its own private, disposable working directory;
- generates `cassandra.yaml` from your settings, including random free ports;
- starts Cassandra, waits until it accepts connections, and shuts it down cleanly;
- loads CQL scripts into the database.

## Documentation

- [Reference documentation (latest release)](https://nosan.github.io/embedded-cassandra/latest)
- [All versions](https://nosan.github.io/embedded-cassandra)

## Requirements

- Java 11 or newer. By default, Cassandra runs on the same JDK, so it must be supported by the Cassandra version you
  start (set `JAVA_HOME` otherwise).
- Linux or macOS (Windows via WSL).
- Apache Cassandra 4.0 or newer (defaults to `5.0.9`).

## Installation

Maven:

```xml
<dependency>
    <groupId>com.github.nosan</groupId>
    <artifactId>embedded-cassandra</artifactId>
    <version>5.0.4</version>
    <scope>test</scope>
</dependency>
```

Gradle:

```groovy
testImplementation 'com.github.nosan:embedded-cassandra:5.0.4'
```

## Quick Start

```java
import java.net.InetSocketAddress;

import com.datastax.oss.driver.api.core.CqlSession;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.Settings;
import com.github.nosan.embedded.cassandra.cql.CqlScript;

public class CassandraExample {

	public static void main(String[] args) {
		Cassandra cassandra = new CassandraBuilder().build();
		cassandra.start();
		try {
			Settings settings = cassandra.getSettings();
			try (CqlSession session = CqlSession.builder()
					.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
					.withLocalDatacenter("datacenter1")
					.build()) {
				CqlScript.ofClassPath("schema.cql").forEachStatement(session::execute);
			}
		}
		finally {
			cassandra.stop();
		}
	}

}
```

> The first start downloads Apache Cassandra and may take a while. Subsequent starts reuse the download.

`CassandraBuilder` lets you customize almost everything, for example:

```java
Cassandra cassandra = new CassandraBuilder()
		.version("5.0.9")
		.addConfigProperty("native_transport_port", 0)            // random free port
		.addConfigProperty("authenticator", "PasswordAuthenticator")
		.addJvmOptions("-Xmx512m")
		.startupTimeout(Duration.ofMinutes(1))
		.build();
```

See the [reference documentation](https://nosan.github.io/embedded-cassandra/latest) for all options and how-to guides
(SSL, authentication, random ports, shared instances across tests, offline usage, and more).

## Issues

Embedded Cassandra uses GitHub's issue tracker for bug reports and feature requests. To raise an issue, please follow
this [link](https://github.com/nosan/embedded-cassandra/issues).

Questions are welcome on [Stack Overflow](https://stackoverflow.com/questions/tagged/embedded-cassandra) with the
`embedded-cassandra` tag.

## Contributing

Contributions are welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) before submitting a pull request.

## Building from Source

Embedded Cassandra is built with the [Maven Wrapper](https://github.com/takari/maven-wrapper) and requires `JDK 11`:

```bash
./mvnw clean verify
```

## License

Embedded Cassandra is released under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
