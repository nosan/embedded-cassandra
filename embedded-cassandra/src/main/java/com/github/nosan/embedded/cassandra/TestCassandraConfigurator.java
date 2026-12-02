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
 * A {@link CassandraBuilderConfigurator} for a single Cassandra node in tests, whose data
 * is deleted when it stops:
 * <ul>
 * <li>a 512 MB heap ({@code MAX_HEAP_SIZE=512M}), instead of one sized from the memory of
 * the machine, with a 128 MB young generation ({@code HEAP_NEWSIZE=128M}) for the CMS
 * collector of Cassandra 4, instead of one sized from its cores;</li>
 * <li>a ring delay of one second ({@code cassandra.ring_delay_ms}), because a single node
 * has no other nodes to wait for;</li>
 * <li>no snapshots before {@code TRUNCATE} and {@code DROP} ({@code auto_snapshot});</li>
 * <li>no {@code fsync} of the system tables ({@code cassandra.unsafesystem}) or of the
 * data files ({@code cassandra.skip_sync}), which makes schema changes, {@code TRUNCATE}
 * and {@code DROP} several times faster, but loses data if the machine crashes.</li>
 * </ul>
 * It leaves the ports alone; combine it with {@link RandomPortsCassandraConfigurator} for
 * free ports. Apply it first, so that anything configured afterwards overrides these
 * defaults:
 *
 * <pre class="code">
 * Cassandra cassandra = new CassandraBuilder().configure(new TestCassandraConfigurator())
 * 	.addEnvironmentVariable("MAX_HEAP_SIZE", "1G")
 * 	.build();
 * </pre>
 * <p>
 * Don't use it for a node whose data must survive a crash of the machine, or for a node
 * that joins a cluster: with the short ring delay, the node may join before it has
 * learned about the other nodes.
 *
 * @author Dmytro Nosan
 * @see RandomPortsCassandraConfigurator
 * @see CassandraBuilder#configure(CassandraBuilderConfigurator)
 * @since 5.1.0
 */
public final class TestCassandraConfigurator implements CassandraBuilderConfigurator {

	@Override
	public void configure(CassandraBuilder builder) {
		builder.addEnvironmentVariable("MAX_HEAP_SIZE", "512M")
			.addEnvironmentVariable("HEAP_NEWSIZE", "128M")
			.addSystemProperty("cassandra.ring_delay_ms", 1000)
			.addConfigProperty("auto_snapshot", false)
			.addSystemProperty("cassandra.unsafesystem", true)
			.addSystemProperty("cassandra.skip_sync", true);
	}

}
