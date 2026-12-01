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
 * {@link #configurators() configurators}, by default {@link TestCassandraConfigurator} on
 * the standard ports. Tests get it by declaring a {@link Cassandra} parameter:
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
 * with the same {@link #configurators() configurators} share Cassandra, and different
 * configurators start separate instances. Instances can run at the same time only if they
 * use different ports, e.g. with {@link RandomPortsCassandraConfigurator}.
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
	 * The configurators that customize the {@link CassandraBuilder}, applied in order, so
	 * a later one can override what an earlier one sets. Each must have a no-argument
	 * constructor. Defaults to {@link TestCassandraConfigurator}; add
	 * {@link RandomPortsCassandraConfigurator} for free ports: <pre class="code">
	 * &#064;EmbeddedCassandra(configurators = { TestCassandraConfigurator.class,
	 * 		RandomPortsCassandraConfigurator.class })
	 * </pre> Listing configurators replaces the default, so list
	 * {@link TestCassandraConfigurator} too to keep it.
	 * @return the configurators
	 */
	Class<? extends CassandraBuilderConfigurator>[] configurators() default TestCassandraConfigurator.class;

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
		 * classes with the same configurators, in the same order, and stopped when the
		 * test run (the JUnit launcher session) ends. This is the fastest scope, because
		 * Cassandra starts only once.
		 * <p>
		 * <strong>Note:</strong> this scope relies on
		 * {@code ExtensionContext.StoreScope.LAUNCHER_SESSION}, which is experimental in
		 * JUnit 6 and may change in a future JUnit release.
		 */
		LAUNCHER_SESSION

	}

}
