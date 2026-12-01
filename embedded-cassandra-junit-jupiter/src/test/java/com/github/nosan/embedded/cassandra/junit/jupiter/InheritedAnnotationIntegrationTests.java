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

package com.github.nosan.embedded.cassandra.junit.jupiter;

import org.junit.jupiter.api.Test;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.Settings;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for an {@link EmbeddedCassandra} annotation inherited from
 * {@link AbstractCassandraIntegrationTests}.
 *
 * @author Dmytro Nosan
 */
// tag::subclass[]
class InheritedAnnotationIntegrationTests extends AbstractCassandraIntegrationTests {

	@Test
	void usesCassandraOfBaseClass(Settings settings) {
		// end::subclass[]
		// the session Cassandra with the default configurator
		// tag::subclass[]
		assertThat(settings.getPort()).isEqualTo(9042);
	}

	// end::subclass[]
	@Test
	void cassandraIsRunning(Cassandra cassandra) {
		assertThat(cassandra.isRunning()).isTrue();
	}
	// tag::subclass[]

}
// end::subclass[]
