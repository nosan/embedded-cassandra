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

import java.net.InetSocketAddress;

import com.datastax.oss.driver.api.core.CqlSession;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.Settings;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for a test class with its own keyspace in a shared Cassandra.
 *
 * @author Dmytro Nosan
 */
// tag::keyspace-per-class[]
class KeyspacePerClassIntegrationTests implements SharedCassandra {

	private static CqlSession session;

	@BeforeAll
	static void createSchema(Cassandra cassandra) {
		Settings settings = cassandra.getSettings();
		session = CqlSession.builder()
			.addContactPoint(new InetSocketAddress(settings.getAddress(), settings.getPort()))
			.withLocalDatacenter("datacenter1")
			.build();
		// a keyspace of its own: other test classes share this Cassandra, but not this
		// data
		session.execute("CREATE KEYSPACE IF NOT EXISTS users_tests "
				+ "WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1}");
		session.execute("CREATE TABLE IF NOT EXISTS users_tests.users (id int PRIMARY KEY, name text)");
	}

	@AfterAll
	static void closeSession() {
		// null if createSchema failed to connect
		if (session != null) {
			session.close();
		}
	}

	@BeforeEach
	void deleteUsers() {
		// every test starts with an empty table, whatever the other tests left behind
		session.execute("TRUNCATE users_tests.users");
	}

	@Test
	void saveUser() {
		session.execute("INSERT INTO users_tests.users (id, name) VALUES (1, 'Alice')");
		assertThat(session.execute("SELECT name FROM users_tests.users WHERE id = 1").one().getString("name"))
			.isEqualTo("Alice");
	}

	@Test
	void noUsers() {
		assertThat(session.execute("SELECT * FROM users_tests.users").all()).isEmpty();
	}

}
// end::keyspace-per-class[]
