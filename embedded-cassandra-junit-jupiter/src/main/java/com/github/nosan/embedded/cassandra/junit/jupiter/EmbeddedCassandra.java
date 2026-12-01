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

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;

/**
 * Starts an embedded {@link Cassandra} for a JUnit Jupiter test class or test method.
 * <p>
 * Cassandra is built by a {@link CassandraBuilder} customized by the
 * {@link #configurator() configurator}. Tests get it by declaring a {@link Cassandra}
 * parameter:
 *
 * <pre class="code">
 * &#064;EmbeddedCassandra
 * class UserRepositoryTests {
 *
 * 	&#064;Test
 * 	void findUser(Cassandra cassandra) {
 * 		Settings settings = cassandra.getSettings();
 * 		// connect to settings.getAddress() and settings.getPort()
 * 	}
 *
 * }
 * </pre>
 * <p>
 * On a test class, the {@link #scope() scope} defines how long Cassandra lives. On a test
 * method, the annotation takes precedence over the one on its class, and Cassandra is
 * started for that method only.
 * <p>
 * Cassandra instances are identified by their scope and {@link #configurator()
 * configurator}: in the {@link Scope#SESSION session} scope, test classes with the same
 * configurator share Cassandra. Different configurators start separate instances, which
 * can run at the same time if they use different ports.
 * <p>
 * The annotation is inherited by subclasses and {@code @Nested} test classes, and can be
 * used as a meta-annotation, to define a composed annotation for a preconfigured
 * Cassandra.
 *
 * @author Dmytro Nosan
 * @see CassandraExtension
 * @since 5.1.0
 */
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@ExtendWith(CassandraExtension.class)
public @interface EmbeddedCassandra {

	/**
	 * The configurator that customizes the {@link CassandraBuilder}. It must have a
	 * no-argument constructor. The default, {@link Defaults}, keeps the defaults of the
	 * builder.
	 * @return the configurator
	 */
	Class<? extends CassandraBuilderConfigurator> configurator() default Defaults.class;

	/**
	 * The lifecycle of Cassandra: when it is started and stopped, and which tests share
	 * it. Defaults to {@link Scope#CLASS}.
	 * <p>
	 * The scope is only used when the annotation is on a test class. On a test method,
	 * Cassandra is always started before that method and stopped after it, like with
	 * {@link Scope#METHOD}.
	 * @return the lifecycle of Cassandra
	 */
	Scope scope() default Scope.CLASS;

	/**
	 * The lifecycle of Cassandra.
	 */
	enum Scope {

		/**
		 * Cassandra is started before the first test of the class, shared by all tests of
		 * the class, and stopped after the last one. This is the default.
		 */
		CLASS,

		/**
		 * Cassandra is started before each test method, and stopped after it, so every
		 * test gets a fresh Cassandra. This is the slowest scope, because every test
		 * waits for Cassandra to start.
		 */
		METHOD,

		/**
		 * Cassandra is started before the first test that needs it, shared by all test
		 * classes with the same configurator, and stopped when the test run (the JUnit
		 * launcher session) ends. This is the fastest scope, because Cassandra starts
		 * only once.
		 * <p>
		 * <strong>Note:</strong> this scope relies on
		 * {@code ExtensionContext.StoreScope.LAUNCHER_SESSION}, which is an experimental
		 * feature of JUnit Jupiter and may change in a future JUnit release.
		 */
		SESSION

	}

	/**
	 * The default configurator, which keeps the defaults of the {@link CassandraBuilder}.
	 */
	final class Defaults implements CassandraBuilderConfigurator {

		@Override
		public void configure(CassandraBuilder builder) {
		}

	}

}
