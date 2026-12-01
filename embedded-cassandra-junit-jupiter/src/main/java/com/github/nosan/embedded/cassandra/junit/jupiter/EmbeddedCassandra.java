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
import com.github.nosan.embedded.cassandra.RandomPortsCassandraConfigurator;
import com.github.nosan.embedded.cassandra.TestCassandraConfigurator;

/**
 * Starts an embedded {@link Cassandra} for a JUnit Jupiter test class.
 * <p>
 * Cassandra is built by a {@link CassandraBuilder} customized by the
 * {@link #configurator() configurator}, by default {@link Defaults}: a disposable node
 * ({@link TestCassandraConfigurator}) on random ports
 * ({@link RandomPortsCassandraConfigurator}). Tests get it by declaring a
 * {@link Cassandra} parameter:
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
 * The {@link #scope() scope} defines how long Cassandra lives. For tests that need a
 * different Cassandra, use a {@code @Nested} test class with its own annotation.
 * <p>
 * In the {@link Scope#TEST_CLASS test class} scope, every annotated class gets its own
 * Cassandra. In the {@link Scope#LAUNCHER_SESSION launcher session} scope, test classes
 * with the same {@link #configurator() configurator} share Cassandra, and different
 * configurators start separate instances. Instances can run at the same time if they use
 * different ports.
 * <p>
 * The annotation is inherited by subclasses, and a {@code @Nested} test class without its
 * own annotation uses the Cassandra of its enclosing class. It can also be declared on an
 * interface that test classes implement: with the launcher session scope, all of them
 * then share one Cassandra. The annotation can also be used as a meta-annotation, to
 * define a composed annotation for a preconfigured Cassandra.
 *
 * @author Dmytro Nosan
 * @see CassandraExtension
 * @since 5.1.0
 */
@Target({ ElementType.TYPE, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@ExtendWith(CassandraExtension.class)
public @interface EmbeddedCassandra {

	/**
	 * The configurator that customizes the {@link CassandraBuilder}. It must have a
	 * no-argument constructor. Defaults to {@link Defaults}. A configurator replaces the
	 * defaults; to build on them, apply {@link Defaults} first:
	 * {@code builder.configure(new EmbeddedCassandra.Defaults())}.
	 * @return the configurator
	 */
	Class<? extends CassandraBuilderConfigurator> configurator() default Defaults.class;

	/**
	 * The lifecycle of Cassandra: when it is started and stopped, and which tests share
	 * it. Defaults to {@link Scope#TEST_CLASS}.
	 * @return the lifecycle of Cassandra
	 */
	Scope scope() default Scope.TEST_CLASS;

	/**
	 * The lifecycle of Cassandra.
	 */
	enum Scope {

		/**
		 * Cassandra is started before the first test of the class, shared by all tests of
		 * the class, and stopped after the last one. This is the default.
		 */
		TEST_CLASS,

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
		LAUNCHER_SESSION

	}

	/**
	 * The default configurator: a disposable node ({@link TestCassandraConfigurator}) on
	 * random ports ({@link RandomPortsCassandraConfigurator}), because several Cassandras
	 * may run at the same time, e.g. one of the launcher session and one of a test class.
	 */
	final class Defaults implements CassandraBuilderConfigurator {

		@Override
		public void configure(CassandraBuilder builder) {
			builder.configure(new TestCassandraConfigurator()).configure(new RandomPortsCassandraConfigurator());
		}

	}

}
