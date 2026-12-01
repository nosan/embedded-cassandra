/*
 * Copyright 2026-present the original author or authors.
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
import com.github.nosan.embedded.cassandra.RandomPortsCassandraConfigurator;
import com.github.nosan.embedded.cassandra.TestCassandraConfigurator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link EmbeddedCassandra} with the
 * {@link EmbeddedCassandra.Scope#LAUNCHER_SESSION launcher session} scope.
 *
 * @author Dmytro Nosan
 */
// tag::session-scope[]
@EmbeddedCassandra(configurators = { TestCassandraConfigurator.class, RandomPortsCassandraConfigurator.class },
		scope = EmbeddedCassandra.Scope.LAUNCHER_SESSION)
class SessionScopeIntegrationTests {

	// end::session-scope[]
	@Test
	void sameCassandraForEveryTest(Cassandra first, Cassandra second) {
		assertThat(first).isSameAs(second);
		assertThat(first.isRunning()).isTrue();
	}
	// tag::session-scope[]

}
// end::session-scope[]
