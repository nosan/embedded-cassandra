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

/**
 * A {@link CassandraBuilderConfigurator} that makes Cassandra listen on free ports, so
 * that several Cassandras never clash, e.g. when builds run at the same time on one
 * machine.
 * <p>
 * The {@code native_transport_port} and {@code storage_port} config properties and the
 * {@code cassandra.jmx.local.port} system property are set to {@code 0}, which is
 * replaced with a free port when Cassandra starts, and the node is its own seed. Read the
 * picked client port from {@link Cassandra#getSettings()}.
 *
 * @author Dmytro Nosan
 * @see TestCassandraConfigurator
 * @see CassandraBuilder#configure(CassandraBuilderConfigurator)
 * @since 5.1.0
 */
public final class RandomPortsCassandraConfigurator implements CassandraBuilderConfigurator {

	@Override
	public void configure(CassandraBuilder builder) {
		builder.addConfigProperty("native_transport_port", 0)
			.addConfigProperty("storage_port", 0)
			.addSystemProperty("cassandra.jmx.local.port", 0)
			.configure(new SimpleSeedProviderConfigurator("localhost:0"));
	}

}
