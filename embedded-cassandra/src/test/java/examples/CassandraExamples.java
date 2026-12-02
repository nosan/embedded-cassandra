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
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.datastax.oss.driver.api.core.CqlSession;
import org.slf4j.LoggerFactory;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;
import com.github.nosan.embedded.cassandra.DefaultWorkingDirectoryInitializer;
import com.github.nosan.embedded.cassandra.RandomPortsCassandraConfigurator;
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
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(new WebCassandraDirectoryProvider(),
					DefaultWorkingDirectoryInitializer.CopyStrategy.SKIP_EXISTING))
			.build();
		// end::working-directory-initializer-skip-existing[]
	}

	private void workingDirectory() {
		// tag::working-directory[]
		new CassandraBuilder().workingDirectory(() -> Paths.get("target/cassandra")).build();
		// end::working-directory[]
	}

	private void customClasspath() {
		// tag::custom-classpath[]
		new CassandraBuilder().addWorkingDirectoryResource(new ClassPathResource("lib.jar"), "lib/lib.jar").build();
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
		new CassandraBuilder().version("5.0.0").build();
		// end::version[]
	}

	private void configFile() {
		// tag::config-file[]
		new CassandraBuilder().configFile(new ClassPathResource("cassandra.yaml")).build();
		// end::config-file[]
	}

	private void configProperties() {
		// tag::config-property[]
		new CassandraBuilder().addConfigProperty("native_transport_port", 9042)
			.addConfigProperty("storage_port", 7000)
			.addConfigProperty("client_encryption_options.enabled", true)
			.build();
		// end::config-property[]
	}

	private void systemProperties() {
		// tag::system-property[]
		new CassandraBuilder().addSystemProperty("cassandra.native_transport_port", 9042)
			.addSystemProperty("cassandra.jmx.local.port", 7199)
			.build();
		// end::system-property[]
	}

	private void environmentVariables() {
		// tag::environment-variable[]
		new CassandraBuilder().addEnvironmentVariable("JAVA_HOME", System.getProperty("java.home")).build();
		// end::environment-variable[]
	}

	private void jvmOptions() {
		// tag::jvm-options[]
		new CassandraBuilder()
			.addJvmOptions("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=localhost:5005")
			.startupTimeout(Duration.ofHours(1))
			.build();
		// end::jvm-options[]
	}

	private void heap() {
		// tag::heap[]
		new CassandraBuilder().addEnvironmentVariable("MAX_HEAP_SIZE", "512M").build();
		// end::heap[]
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
			// Use a dedicated SSL port if necessary
			.addConfigProperty("native_transport_port_ssl", 9142)
			.build();
		// end::client-encryption-options[]
	}

	private void authenticator() {
		// tag::authenticator[]
		new CassandraBuilder().addConfigProperty("authenticator", "PasswordAuthenticator")
			.addConfigProperty("authorizer", "CassandraAuthorizer")
			.addSystemProperty("cassandra.superuser_setup_delay_ms", 0) // <1>
			.build();
		// end::authenticator[]
	}

	private void randomPorts() {
		// tag::random-ports[]
		new CassandraBuilder().configure(new RandomPortsCassandraConfigurator()).build();
		// end::random-ports[]
	}

	private void randomPortsManually() {
		// tag::random-ports-manually[]
		new CassandraBuilder().addSystemProperty("cassandra.native_transport_port", 0)
			.addSystemProperty("cassandra.storage_port", 0)
			.addSystemProperty("cassandra.jmx.local.port", 0)
			.configure(new SimpleSeedProviderConfigurator("localhost:0"))
			.build();
		// end::random-ports-manually[]
	}

	private void seeds() {
		// tag::configure-seeds[]
		new CassandraBuilder()
			.configure(new SimpleSeedProviderConfigurator().addSeeds("localhost", "127.0.0.1")
				.addSeed("localhost", 7000)
				.addSeed("localhost", 0)) // <1>
			.build();
		// end::configure-seeds[]
	}

	private void cluster() {
		// tag::cluster[]
		List<Cassandra> nodes = new ArrayList<>();
		try {
			String seed = "127.0.0.1:0"; // <1>
			for (int i = 0; i < 3; i++) {
				Cassandra node = new CassandraBuilder().name("node" + i)
					.addConfigProperty("cluster_name", "Test Cluster") // <2>
					.addConfigProperty("storage_port", 0) // <3>
					.addConfigProperty("native_transport_port", 0)
					.addSystemProperty("cassandra.jmx.local.port", 0)
					.configure(new SimpleSeedProviderConfigurator(seed))
					.addConfigProperty("auto_bootstrap", false) // <4>
					.addSystemProperty("cassandra.skip_wait_for_gossip_to_settle", 0)
					.build();
				nodes.add(node);
				node.start(); // <5>
				if (i == 0) {
					seed = "127.0.0.1:" + node.getSettings().getConfigProperties().get("storage_port"); // <6>
				}
			}
			Settings settings = nodes.get(0).getSettings();
			try (CqlSession session = CqlSession.builder()
				.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
				.withLocalDatacenter("datacenter1")
				.build()) {
				session.execute("CREATE KEYSPACE test WITH replication = "
						+ "{'class': 'SimpleStrategy', 'replication_factor': 3}");
			}
		}
		finally {
			for (int i = nodes.size() - 1; i >= 0; i--) {
				nodes.get(i).stop();
			}
		}
		// end::cluster[]
	}

	private void configurator() {
		// tag::configurator[]
		CassandraBuilderConfigurator smallHeap = (builder) -> builder.addEnvironmentVariable("MAX_HEAP_SIZE", "512M");

		Cassandra cassandra = new CassandraBuilder().configure(smallHeap).build();
		// end::configurator[]
	}

	private void configuratorAndThen() {
		// tag::configurator-and-then[]
		CassandraBuilderConfigurator smallHeap = (builder) -> builder.addEnvironmentVariable("MAX_HEAP_SIZE", "512M");
		CassandraBuilderConfigurator fastStartup = (builder) -> builder.addSystemProperty("cassandra.ring_delay_ms",
				1000);

		Cassandra cassandra = new CassandraBuilder().configure(smallHeap.andThen(fastStartup)).build();
		// end::configurator-and-then[]
	}

	private void startupTimeout() {
		// tag::startup-timeout[]
		new CassandraBuilder().startupTimeout(Duration.ofMinutes(1)).build();
		// end::startup-timeout[]
	}

	private void ringDelay() {
		// tag::ring-delay[]
		new CassandraBuilder().addSystemProperty("cassandra.ring_delay_ms", 1000).build();
		// end::ring-delay[]
	}

	private void proxy() {
		// tag::proxy[]
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(new WebCassandraDirectoryProvider(
					new JdkHttpClient(new Proxy(Proxy.Type.HTTP, new InetSocketAddress("proxy.example.com", 8080))))))
			.build();
		// end::proxy[]
	}

	private void downloadDirectory() {
		// tag::download-directory[]
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(
					new WebCassandraDirectoryProvider(Paths.get("/opt/cassandra-downloads"))))
			.build();
		// end::download-directory[]
	}

	private void checksumNotRequired() {
		// tag::checksum-not-required[]
		new CassandraBuilder()
			.workingDirectoryInitializer(new DefaultWorkingDirectoryInitializer(new WebCassandraDirectoryProvider(
					new JdkHttpClient(), Paths.get(System.getProperty("user.home")), false)))
			.build();
		// end::checksum-not-required[]
	}

	private void localDistribution() {
		// tag::local-distribution[]
		new CassandraBuilder().version("5.0.9")
			.workingDirectoryInitializer(
					new DefaultWorkingDirectoryInitializer(version -> Paths.get("/opt/apache-cassandra-" + version)))
			.build();
		// end::local-distribution[]
	}

	private void name() {
		// tag::name[]
		new CassandraBuilder().name("cassandra-node-1").build();
		// end::name[]
	}

	private void shutdownHook() {
		// tag::shutdown-hook[]
		new CassandraBuilder().registerShutdownHook(false).build();
		// end::shutdown-hook[]
	}

	private void logger() {
		// tag::logger[]
		new CassandraBuilder().logger(LoggerFactory.getLogger("Cassandra")).build();
		// end::logger[]
	}

	private void workingDirectoryCustomizer() {
		// tag::working-directory-customizer[]
		new CassandraBuilder().addWorkingDirectoryCustomizers(new WorkingDirectoryCustomizer() {

			@Override
			public void customize(Path workingDirectory, Version version) throws IOException {
				// Custom logic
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
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.doNothing()).build();
		// end::working-directory-destroyer-nothing[]

		// tag::working-directory-destroyer-all[]
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.deleteAll()).build();
		// end::working-directory-destroyer-all[]

		// tag::working-directory-destroyer-delete-only[]
		new CassandraBuilder().workingDirectoryDestroyer(WorkingDirectoryDestroyer.deleteOnly("data", "logs")).build();
		// end::working-directory-destroyer-delete-only[]
	}

	private void addWorkingDirectoryResource() {
		// tag::add-resource[]
		new CassandraBuilder().addWorkingDirectoryResource(new ClassPathResource("cassandra-rackdc.properties"),
				"conf/cassandra-rackdc.properties");
		// end::add-resource[]
	}

	private void cqlStatements() {
		CqlSession session = null;
		// tag::cql[]

		CqlScript.ofClassPath("schema.cql").forEachStatement(session::execute);

		CqlDataSet.ofClassPaths("schema.cql", "V1__table.cql", "V2__table.cql").forEachStatement(session::execute);

		CqlScript.ofResource(new FileSystemResource(new File("schema.cql"))).forEachStatement(session::execute);

		CqlDataSet
			.ofResources(new FileSystemResource(new File("schema.cql")),
					new FileSystemResource(new File("V1__table.cql")))
			.forEachStatement(session::execute);

		// end::cql[]

		// tag::cql-builder[]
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
		new CassandraBuilder().addSystemProperty("java.security.manager", "allow").build();
		// end::security-manager[]
	}

}
