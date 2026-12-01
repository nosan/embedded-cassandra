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

package com.github.nosan.embedded.cassandra;

import java.util.Objects;

/**
 * A reusable piece of {@link CassandraBuilder} configuration, applied with
 * {@link CassandraBuilder#configure(CassandraBuilderConfigurator)}.
 *
 * @author Dmytro Nosan
 * @see TestCassandraConfigurator
 * @see RandomPortsCassandraConfigurator
 * @see SimpleSeedProviderConfigurator
 * @see CassandraBuilder#configure(CassandraBuilderConfigurator)
 * @since 4.0.0
 */
public interface CassandraBuilderConfigurator {

	/**
	 * Configure the builder.
	 * @param builder the builder to configure
	 */
	void configure(CassandraBuilder builder);

	/**
	 * Returns a composed configurator that applies this configurator and then the given
	 * one, so the given configurator can override what this one sets.
	 * <p>
	 * For example, {@code configurator.andThen(new SimpleSeedProviderConfigurator())}
	 * applies {@code configurator} first, and then the seed provider.
	 * @param after the configurator to apply after this one
	 * @return A new configurator that applies this configurator and then the given one
	 * @throws NullPointerException If the given configurator is {@code null}
	 * @since 5.1.0
	 */
	default CassandraBuilderConfigurator andThen(CassandraBuilderConfigurator after) {
		Objects.requireNonNull(after, "Cassandra Builder Configurator must not be null");
		return (builder) -> {
			configure(builder);
			after.configure(builder);
		};
	}

}
