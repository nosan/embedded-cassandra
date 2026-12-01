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

package com.github.nosan.embedded.cassandra;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link CassandraBuilderConfigurator}.
 *
 * @author Dmytro Nosan
 */
class CassandraBuilderConfiguratorTests {

	private final CassandraBuilder builder = new CassandraBuilder();

	@Test
	void andThenAppliesThisConfiguratorAndThenTheGivenOne() {
		List<String> calls = new ArrayList<>();
		CassandraBuilderConfigurator first = (builder) -> {
			assertThat(builder).isSameAs(this.builder);
			calls.add("first");
		};
		CassandraBuilderConfigurator second = (builder) -> {
			assertThat(builder).isSameAs(this.builder);
			calls.add("second");
		};
		this.builder.configure(first.andThen(second));
		assertThat(calls).containsExactly("first", "second");
	}

	@Test
	void andThenNullConfigurator() {
		CassandraBuilderConfigurator configurator = (builder) -> {
		};
		assertThatThrownBy(() -> configurator.andThen(null)).isInstanceOf(NullPointerException.class)
			.hasMessage("Cassandra Builder Configurator must not be null");
	}

}
