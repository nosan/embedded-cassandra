/*
 * Copyright 2020-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package examples;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;

import com.datastax.oss.driver.api.core.CqlSession;
import org.slf4j.LoggerFactory;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;
import com.github.nosan.embedded.cassandra.DefaultWorkingDirectoryInitializer;
import com.github.nosan.embedded.cassandra.Settings;
import com.github.nosan.embedded.cassandra.SimpleSeedProviderConfigurator;
import com.github.nosan.embedded.cassandra.Version;
import com.github.nosan.embedded.cassandra.WebCassandraDirectoryProvider;
import com.github.nosan.embedded.cassandra.WorkingDirectoryCustomizer;
import com.github.nosan.embedded.cassandra.WorkingDirectoryDestroyer;
import com.github.nosan.embedded.cassandra.WorkingDirectoryInitializer;
import com.github.nosan.embedded.cassandra.commons.ClassPathResource;
import com.github.nosan.embedded.cassandra.commons.FileSystemResource;
import com.github.nosan.embedded.cassandra.commons.web.JdkHttpClient;
import com.github.nosan.embedded.cassandra.cql.CqlDataSet;
import com.github.nosan.embedded.cassandra.cql.CqlScript;

/**
 * Cassandra examples.
 *
 * @author Dmytro Nosan
 */
public class CassandraExamples {

	private void builder() {
		// tag::builder[]
		// build() only creates the node, nothing is started yet
		Cassandra cassandra = new CassandraBuilder()
			// which Cassandra to run
			.version("5.0.9")
			// a cassandra.yaml setting: clients connect on port 9043 instead of 9042
			.addConfigProperty("native_transport_port", 9043)
			// a 512 MB heap for Cassandra's JVM
			.addJvmOptions("-Xms512m", "-Xmx512m")
			.build();
		// end::builder[]
	}

	private void settings() {
		Cassandra cassandra = new CassandraBuilder().build();
		cassandra.start();
		// tag::settings[]
		// the address and port Cassandra really listens on, also when the port was random
		Settings settings = cassandra.getSettings();
		InetSocketAddress contactPoint = new InetSocketAddress(settings.getAddress(), settings.getPort());
		// end::settings[]
	}

	private void configurator() {
		// tag::configure[]
		// applies everything SmallHeapConfigurator sets to this builder
		new CassandraBuilder().configure(new SmallHeapConfigurator()).build();
		// end::configure[]
	}

	private void workingDirectoryInitializer() {
		// tag::working-directory-initializer[]
		new CassandraBuilder().workingDirectoryInitializer(new WorkingDirectoryInitializer() {

			@Override
			public void init(Path workingDirectory, Version version) throws IOException {
				// Custom logic
			}
		}).build();
		// end::working-directory-initializer[]

		// tag::working-directory-initializer-skip-existing[]
		// files that are already in the working directory are kept instead of replaced
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(new WebCassandraDirectoryProvider(),
					DefaultWorkingDirectoryInitializer.CopyStrategy.SKIP_EXISTING))
			.build();
		// end::working-directory-initializer-skip-existing[]
	}

	private void workingDirectory() {
		// tag::working-directory[]
		// a new directory for every node in the build directory, easy to find after a
		// test run: target/ with Maven, build/ with Gradle
		Path buildDirectory = Paths.get("target");
		new CassandraBuilder().workingDirectory(
				() -> Files.createTempDirectory(Files.createDirectories(buildDirectory.resolve("cassandra")), "node-"))
			.build();
		// end::working-directory[]
	}

	private void customClasspath() {
		// tag::custom-classpath[]
		// Cassandra loads every jar in lib/, so this copies my-trigger.jar from the class
		// path there
		new CassandraBuilder()
			.addWorkingDirectoryResource(new ClassPathResource("my-trigger.jar"), "lib/my-trigger.jar")
			.build();
		// end::custom-classpath[]
	}

	private void quickStart() {
		// tag::quick-start[]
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
		// end::quick-start[]
	}

	private void version() {
		// tag::version[]
		// any version from 4.0 on; the default is 5.0.9
		new CassandraBuilder().version("4.1.12").build();
		// end::version[]
	}

	private void configFile() {
		// tag::config-file[]
		// your own cassandra.yaml from the class path replaces the one that comes with
		// Cassandra
		new CassandraBuilder().configFile(new ClassPathResource("cassandra.yaml")).build();
		// end::config-file[]
	}

	private void configProperties() {
		// tag::config-property[]
		new CassandraBuilder()
			// native_transport_port: 9000
			.addConfigProperty("native_transport_port", 9000)
			// audit_logging_options:
			// enabled: true
			.addConfigProperty("audit_logging_options.enabled", true)
			.build();
		// end::config-property[]
	}

	private void systemProperties() {
		// tag::system-property[]
		new CassandraBuilder()
			// passed to Cassandra's JVM as -Dcassandra.native_transport_port=9043
			.addSystemProperty("cassandra.native_transport_port", 9043)
			// passed as -Dcassandra.jmx.local.port=7299
			.addSystemProperty("cassandra.jmx.local.port", 7299)
			.build();
		// end::system-property[]
	}

	private void environmentVariables() {
		// tag::environment-variable[]
		// Cassandra runs on this JDK instead of the one that runs your code,
		// e.g., because Cassandra 4.1 doesn't run on Java 17 or newer
		new CassandraBuilder().addEnvironmentVariable("JAVA_HOME", "/usr/lib/jvm/java-11").build();
		// end::environment-variable[]
	}

	private void jvmOptions() {
		// tag::jvm-options[]
		// a fixed 512 MB heap; set both: Cassandra's start script sets -Xms from the
		// machine's
		// memory unless it's given, and a -Xms larger than -Xmx fails the start
		new CassandraBuilder().addJvmOptions("-Xms512m", "-Xmx512m").build();
		// end::jvm-options[]
	}

	private void clientEncryptionOptions() {
		// tag::client-encryption-options[]
		ClassPathResource keystore = new ClassPathResource("server.keystore");
		ClassPathResource truststore = new ClassPathResource("server.truststore");
		new CassandraBuilder().addWorkingDirectoryResource(keystore, "conf/server.keystore")
			.addWorkingDirectoryResource(truststore, "conf/server.truststore")
			.addConfigProperty("client_encryption_options.enabled", true)
			.addConfigProperty("client_encryption_options.require_client_auth", true)
			.addConfigProperty("client_encryption_options.optional", false)
			.addConfigProperty("client_encryption_options.keystore", "conf/server.keystore")
			.addConfigProperty("client_encryption_options.truststore", "conf/server.truststore")
			.addConfigProperty("client_encryption_options.keystore_password", "123456")
			.addConfigProperty("client_encryption_options.truststore_password", "123456")
			// encrypted clients connect to this port, and native_transport_port stays
			// unencrypted
			.addConfigProperty("native_transport_port_ssl", 9142)
			.build();
		// end::client-encryption-options[]
	}

	private void authenticator() {
		// tag::authenticator[]
		// clients log in as cassandra/cassandra, the default superuser
		new CassandraBuilder().addConfigProperty("authenticator", "PasswordAuthenticator")
			.addConfigProperty("authorizer", "CassandraAuthorizer")
			.addSystemProperty("cassandra.superuser_setup_delay_ms", 0) // <1>
			.build();
		// end::authenticator[]
	}

	private void randomPorts() {
		// tag::random-ports[]
		new CassandraBuilder()
			// 0 means a free port, chosen when Cassandra starts
			.addSystemProperty("cassandra.native_transport_port", 0)
			.addSystemProperty("cassandra.storage_port", 0)
			.addSystemProperty("cassandra.jmx.local.port", 0)
			// the seed must use the same random storage port
			.configure(new SimpleSeedProviderConfigurator("localhost:0"))
			.build();
		// end::random-ports[]
	}

	private void seeds() {
		// tag::configure-seeds[]
		new CassandraBuilder().configure(new SimpleSeedProviderConfigurator()
			// seeds on the default storage port
			.addSeeds("10.0.0.1", "10.0.0.2")
			// a seed on another storage port
			.addSeed("10.0.0.3", 7001)
			.addSeed("localhost", 0)) // <1>
			.build();
		// end::configure-seeds[]
	}

	private void startupTimeout() {
		// tag::startup-timeout[]
		// wait up to 5 minutes, instead of 2, for Cassandra to become ready
		new CassandraBuilder().startupTimeout(Duration.ofMinutes(5)).build();
		// end::startup-timeout[]
	}

	private void ringDelay() {
		// tag::ring-delay[]
		// wait 1 second, instead of 30, for gossip from other nodes
		new CassandraBuilder().addSystemProperty("cassandra.ring_delay_ms", 1000).build();
		// end::ring-delay[]
	}

	private void proxy() {
		// tag::proxy[]
		// downloads Cassandra through the HTTP proxy proxy.example.com:8080
		Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("proxy.example.com", 8080));
		new CassandraBuilder()
			.workingDirectoryInitializer(
					new DefaultWorkingDirectoryInitializer(new WebCassandraDirectoryProvider(new JdkHttpClient(proxy))))
			.build();
		// end::proxy[]
	}

	private void downloadDirectory() {
		// tag::download-directory[]
		// downloads go to /opt/cassandra-downloads/.embedded-cassandra/<version> instead
		// of ~/.embedded-cassandra
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(
					new WebCassandraDirectoryProvider(Paths.get("/opt/cassandra-downloads"))))
			.build();
		// end::download-directory[]
	}

	private void checksumNotRequired() {
		// tag::checksum-not-required[]
		boolean checksumRequired = false;
		// downloads to ~/.embedded-cassandra as usual, but a missing checksum no longer
		// fails the download
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(new WebCassandraDirectoryProvider(
					new JdkHttpClient(), Paths.get(System.getProperty("user.home")), checksumRequired)))
			.build();
		// end::checksum-not-required[]
	}

	private void localDistribution() {
		// tag::local-distribution[]
		// copies Cassandra from /opt/apache-cassandra-5.0.9 instead of downloading it
		new CassandraBuilder().version("5.0.9")
			.workingDirectoryInitializer(
					new DefaultWorkingDirectoryInitializer(version -> Paths.get("/opt/apache-cassandra-" + version)))
			.build();
		// end::local-distribution[]
	}

	private void name() {
		// tag::name[]
		// log lines and threads of this node are named cassandra-node-1 instead of
		// cassandra-0
		new CassandraBuilder().name("cassandra-node-1").build();
		// end::name[]
	}

	private void shutdownHook() {
		// tag::shutdown-hook[]
		// on by default; turned off, Cassandra keeps running if your program exits
		// without stop()
		new CassandraBuilder().registerShutdownHook(false).build();
		// end::shutdown-hook[]
	}

	private void logger() {
		// tag::logger[]
		// everything Cassandra prints is logged by the SLF4J logger named "Cassandra"
		new CassandraBuilder().logger(LoggerFactory.getLogger("Cassandra")).build();
		// end::logger[]
	}

	private void workingDirectoryCustomizer() {
		// tag::working-directory-customizer[]
		new CassandraBuilder().addWorkingDirectoryCustomizers(new WorkingDirectoryCustomizer() {

			@Override
			public void customize(Path workingDirectory, Version version) throws IOException {
				// runs after Cassandra's files are copied, and before Cassandra starts
				Path rackdc = workingDirectory.resolve("conf/cassandra-rackdc.properties");
				Files.writeString(rackdc, "dc=dc1\nrack=rack1\n");
			}
		}).build();
		// end::working-directory-customizer[]
	}

	private void workingDirectoryDestroyer() {
		// tag::working-directory-destroyer[]
		new CassandraBuilder().workingDirectoryDestroyer(new WorkingDirectoryDestroyer() {

			@Override
			public void destroy(Path workingDirectory, Version version) throws IOException {
				// Custom logic
			}
		}).build();
		// end::working-directory-destroyer[]

		// tag::working-directory-destroyer-nothing[]
		// the working directory is never deleted
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.doNothing()).build();
		// end::working-directory-destroyer-nothing[]

		// tag::working-directory-destroyer-all[]
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.deleteAll()).build();
		// end::working-directory-destroyer-all[]

		// tag::working-directory-destroyer-delete-only[]
		// only data/ and logs/ are deleted; the rest of the working directory is kept
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.deleteOnly("data", "logs")).build();
		// end::working-directory-destroyer-delete-only[]

		// tag::working-directory-destroyer-keep-on-failure[]
		// deleted after a clean stop, kept if Cassandra failed to start or crashed
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.keepOnFailure()).build();
		// end::working-directory-destroyer-keep-on-failure[]
	}

	private void addWorkingDirectoryResource() {
		// tag::add-resource[]
		// copies cassandra-rackdc.properties from the class path to conf/ in the working
		// directory
		new CassandraBuilder()
			.addWorkingDirectoryResource(new ClassPathResource("cassandra-rackdc.properties"),
					"conf/cassandra-rackdc.properties")
			.build();
		// end::add-resource[]
	}

	private void cqlStatements() {
		CqlSession session = null;
		// tag::cql[]
		// one script from the class path, executed statement by statement
		CqlScript.ofClassPath("schema.cql").forEachStatement(session::execute);

		// several scripts from the class path, in this order
		CqlDataSet.ofClassPaths("schema.cql", "V1__table.cql", "V2__table.cql").forEachStatement(session::execute);

		// the same with files on disk
		CqlScript.ofResource(new FileSystemResource(new File("schema.cql"))).forEachStatement(session::execute);
		CqlDataSet
			.ofResources(new FileSystemResource(new File("schema.cql")),
					new FileSystemResource(new File("V1__table.cql")))
			.forEachStatement(session::execute);
		// end::cql[]

		// tag::cql-builder[]
		// a script from the class path, then a CQL string with any number of statements,
		// then single statements
		CqlDataSet dataSet = CqlDataSet.builder()
			.addResource(new ClassPathResource("schema.cql"))
			.addScript("CREATE TABLE IF NOT EXISTS test.users (id int PRIMARY KEY, name text)")
			.addStatements("INSERT INTO test.users (id, name) VALUES (1, 'Alice')")
			.build();
		dataSet.forEachStatement(session::execute);
		// end::cql-builder[]
	}

	private void jdk21SecurityManager() {
		// tag::security-manager[]
		// passed as -Djava.security.manager=allow, which lets Cassandra install its
		// Security Manager
		new CassandraBuilder().addSystemProperty("java.security.manager", "allow").build();
		// end::security-manager[]
	}

	// tag::configurator[]
	public static class SmallHeapConfigurator implements CassandraBuilderConfigurator {

		@Override
		public void configure(CassandraBuilder builder) {
			// a 512 MB heap instead of one sized from the machine's memory
			builder.addJvmOptions("-Xms512m", "-Xmx512m");
		}

	}
	// end::configurator[]

}
