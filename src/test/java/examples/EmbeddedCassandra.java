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

package examples;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;

/**
 * Starts a Cassandra for the annotated test class or test method.
 * <p>
 * On a test class, the {@link #scope() scope} defines how long Cassandra lives. On a test
 * method, Cassandra is started for that method only, and the annotation takes precedence
 * over the one on its class.
 *
 * @author Dmytro Nosan
 * @see CassandraExtension
 */
// tag::annotation[]
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ExtendWith(CassandraExtension.class)
public @interface EmbeddedCassandra {

	/**
	 * The configurator to apply to the {@code CassandraBuilder}. It must have a
	 * no-argument constructor. Test classes with the same configurator share Cassandra
	 * (in the {@link Scope#SESSION session} scope).
	 * @return the configurator
	 */
	Class<? extends CassandraBuilderConfigurator> configurator() default Defaults.class;

	/**
	 * How long Cassandra lives, if the annotation is on a test class. It is ignored on a
	 * test method, where Cassandra always lives for that method.
	 * @return the scope
	 */
	Scope scope() default Scope.SESSION;

	/**
	 * How long Cassandra lives.
	 */
	enum Scope {

		/**
		 * Cassandra is started before the test class, and stopped after it.
		 */
		CLASS,

		/**
		 * Cassandra is started before each test method, and stopped after it. Use it when
		 * every test needs a fresh Cassandra.
		 */
		METHOD,

		/**
		 * Cassandra is started once and shared by all test classes with the same
		 * configurator. It is stopped when the test run ends.
		 */
		SESSION

	}

	/**
	 * Keeps the defaults of the {@code CassandraBuilder}.
	 */
	final class Defaults implements CassandraBuilderConfigurator {

		@Override
		public void configure(CassandraBuilder builder) {
		}

	}

}
// end::annotation[]
