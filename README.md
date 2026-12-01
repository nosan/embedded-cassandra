Embedded Cassandra
==================
[![Build](https://github.com/nosan/embedded-cassandra/actions/workflows/build.yml/badge.svg?branch=master)](https://github.com/nosan/embedded-cassandra/actions/workflows/build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.github.nosan/embedded-cassandra)](https://central.sonatype.com/artifact/com.github.nosan/embedded-cassandra)

Embedded Cassandra starts and stops a real [Apache Cassandra](https://cassandra.apache.org) from Java code, typically
for integration tests.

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

With JUnit Jupiter, the `embedded-cassandra-junit-jupiter` module starts Cassandra for your tests with
`@EmbeddedCassandra`, configured for tests: a smaller heap, a faster startup and free ports.

## Documentation

The [reference documentation](https://nosan.github.io/embedded-cassandra/latest) covers installation, requirements,
configuration, JUnit Jupiter, and how-to guides. Documentation for other versions is
[also available](https://nosan.github.io/embedded-cassandra).

## Issues

Embedded Cassandra uses GitHub's [issue tracker](https://github.com/nosan/embedded-cassandra/issues) for bug reports
and feature requests. Questions are welcome on
[Stack Overflow](https://stackoverflow.com/questions/tagged/embedded-cassandra) with the `embedded-cassandra` tag.

## Contributing

Contributions are welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build the project and submit a pull
request.

## License

Embedded Cassandra is released under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
