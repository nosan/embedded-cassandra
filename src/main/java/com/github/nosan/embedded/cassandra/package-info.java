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

/**
 * Embedded Cassandra: start and stop a real Apache Cassandra node from Java code, typically for integration tests.
 *
 * <h2>Main concepts</h2>
 * <ul>
 *     <li>{@link com.github.nosan.embedded.cassandra.Cassandra} - a single Cassandra node that can be
 *     {@link com.github.nosan.embedded.cassandra.Cassandra#start() started} and
 *     {@link com.github.nosan.embedded.cassandra.Cassandra#stop() stopped}. Cassandra runs in a separate process;
 *     {@code start()} blocks until the node accepts client connections.</li>
 *     <li>{@link com.github.nosan.embedded.cassandra.CassandraBuilder} - configures and creates {@code Cassandra}
 *     instances: version, {@code cassandra.yaml} properties, system properties, environment variables, JVM options,
 *     timeouts, logging, and the working directory.</li>
 *     <li>{@link com.github.nosan.embedded.cassandra.Settings} - the effective runtime settings (address, ports,
 *     configuration) of a started node.</li>
 *     <li><em>Working directory</em> - a private copy of the Cassandra distribution used as {@code CASSANDRA_HOME}. It
 *     is populated by a {@link com.github.nosan.embedded.cassandra.WorkingDirectoryInitializer} (by default from a
 *     {@link com.github.nosan.embedded.cassandra.CassandraDirectoryProvider} that downloads Cassandra once), adjusted
 *     by {@link com.github.nosan.embedded.cassandra.WorkingDirectoryCustomizer}s, and cleaned up by a
 *     {@link com.github.nosan.embedded.cassandra.WorkingDirectoryDestroyer}.</li>
 *     <li>{@link com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator} - reusable builder configuration,
 *     e.g. {@link com.github.nosan.embedded.cassandra.SimpleSeedProviderConfigurator}.</li>
 *     <li>{@link com.github.nosan.embedded.cassandra.cql.CqlScript} - loads CQL statements from files, resources or
 *     strings.</li>
 * </ul>
 *
 * <h2>Example</h2>
 * <pre>{@code
 * Cassandra cassandra = new CassandraBuilder().build();
 * cassandra.start();
 * try {
 *     Settings settings = cassandra.getSettings();
 *     try (CqlSession session = CqlSession.builder()
 *             .addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
 *             .withLocalDatacenter("datacenter1")
 *             .build()) {
 *         CqlScript.ofClassPath("schema.cql").forEachStatement(session::execute);
 *     }
 * }
 * finally {
 *     cassandra.stop();
 * }
 * }</pre>
 */

package com.github.nosan.embedded.cassandra;
