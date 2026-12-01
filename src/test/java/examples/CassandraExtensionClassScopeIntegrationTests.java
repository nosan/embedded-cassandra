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

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;
import com.github.nosan.embedded.cassandra.Settings;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link CassandraExtension} with a configurator and the
 * {@link EmbeddedCassandra.Scope#CLASS class} scope.
 *
 * @author Dmytro Nosan
 */
// tag::usage[]
@EmbeddedCassandra(configurator = RandomPortsConfigurator.class, scope = EmbeddedCassandra.Scope.CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CassandraExtensionClassScopeIntegrationTests {

	// end::usage[]
	private static Cassandra classCassandra;

	// tag::usage[]

	@Test
	@Order(1)
	void usesRandomPorts(Settings settings) {
		assertThat(settings.getPort()).isNotEqualTo(9042);
	}

	// end::usage[]
	@Test
	@Order(2)
	void sameCassandraForEveryTest(Cassandra first, Cassandra second) {
		assertThat(first).isSameAs(second);
		assertThat(first.isRunning()).isTrue();
		classCassandra = first;
	}

	@Test
	@Order(3)
	@EmbeddedCassandra(configurator = CustomNameConfigurator.class)
	void methodAnnotationStartsAnotherCassandra(Cassandra cassandra) {
		// the Cassandra of the class keeps running next to the one of this method
		assertThat(cassandra).isNotSameAs(classCassandra);
		assertThat(cassandra.isRunning()).isTrue();
		assertThat(classCassandra.isRunning()).isTrue();
		assertThat(cassandra.getSettings().getPort()).isNotEqualTo(classCassandra.getSettings().getPort());
		assertThat(cassandra.getName()).isEqualTo("custom");
	}

	/**
	 * Random ports and a custom name.
	 */
	public static final class CustomNameConfigurator implements CassandraBuilderConfigurator {

		@Override
		public void configure(CassandraBuilder builder) {
			builder.configure(new RandomPortsConfigurator()).name("custom");
		}

	}
	// tag::usage[]

}
// end::usage[]
