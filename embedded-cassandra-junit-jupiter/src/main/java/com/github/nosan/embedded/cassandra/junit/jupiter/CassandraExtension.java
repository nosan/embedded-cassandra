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

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.jupiter.api.extension.ExtensionContext.Store;
import org.junit.jupiter.api.extension.ExtensionContext.StoreScope;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.commons.support.ReflectionSupport;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.CassandraBuilder;
import com.github.nosan.embedded.cassandra.CassandraBuilderConfigurator;

/**
 * JUnit Jupiter extension that starts an embedded {@link Cassandra} for test classes
 * annotated with {@link EmbeddedCassandra @EmbeddedCassandra}, and resolves
 * {@link Cassandra} parameters.
 * <p>
 * Cassandra is kept in an {@link ExtensionContext.Store} that matches its
 * {@link EmbeddedCassandra#scope() scope}, and is stopped when JUnit closes that store.
 * <p>
 * A {@code @Nested} test class uses the Cassandra of its enclosing class, unless it is
 * annotated itself: then it gets its own Cassandra.
 *
 * @author Dmytro Nosan
 * @see EmbeddedCassandra
 * @since 5.1.0
 */
public final class CassandraExtension implements BeforeAllCallback, ParameterResolver {

	// a namespace per scope: the store of a test class also sees the values of the
	// launcher session store
	private static final Namespace TEST_CLASS = Namespace.create(CassandraExtension.class,
			EmbeddedCassandra.Scope.TEST_CLASS);

	private static final Namespace LAUNCHER_SESSION = Namespace.create(CassandraExtension.class,
			EmbeddedCassandra.Scope.LAUNCHER_SESSION);

	// JUnit 6 deprecates getOrComputeIfAbsent in favor of computeIfAbsent, which JUnit 5
	// does not have
	private static final Optional<Method> COMPUTE_IF_ABSENT = ReflectionSupport.findMethod(Store.class,
			"computeIfAbsent", Object.class, Function.class, Class.class);

	@Override
	public void beforeAll(ExtensionContext context) {
		// start Cassandra before the first test of the class
		getCassandra(context);
	}

	@Override
	public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
		return parameterContext.getParameter().getType() == Cassandra.class;
	}

	@Override
	public Object resolveParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
		return getCassandra(extensionContext);
	}

	private static Cassandra getCassandra(ExtensionContext context) {
		Class<?> testClass = context.getRequiredTestClass();
		EmbeddedCassandra annotation = AnnotationSupport
			.findAnnotation(testClass, EmbeddedCassandra.class, context.getEnclosingTestClasses())
			.orElseThrow(
					() -> new ExtensionConfigurationException("@EmbeddedCassandra is not present on " + testClass));
		if (annotation.scope() == EmbeddedCassandra.Scope.LAUNCHER_SESSION) {
			// test classes with the same configurators share Cassandra
			return computeIfAbsent(context.getStore(StoreScope.LAUNCHER_SESSION, LAUNCHER_SESSION),
					List.of(annotation.configurators()), CassandraExtension::start).cassandra;
		}
		ExtensionContext classContext = context;
		while (classContext.getTestMethod().isPresent()) {
			classContext = classContext.getParent().orElseThrow();
		}
		if (!AnnotationSupport.isAnnotated(testClass, EmbeddedCassandra.class)) {
			// a @Nested test class without an annotation uses the Cassandra of its
			// enclosing class
			return getCassandra(classContext.getParent().orElseThrow());
		}
		// the key is the test class: a store also sees the values of its parent stores,
		// which must not be reused, e.g. the Cassandra of an enclosing class with the
		// same configurators
		return computeIfAbsent(classContext.getStore(TEST_CLASS), testClass,
				(key) -> start(List.of(annotation.configurators()))).cassandra;
	}

	private static <K> RunningCassandra computeIfAbsent(Store store, K key, Function<K, RunningCassandra> creator) {
		if (COMPUTE_IF_ABSENT.isPresent()) {
			return (RunningCassandra) ReflectionSupport.invokeMethod(COMPUTE_IF_ABSENT.get(), store, key, creator,
					RunningCassandra.class);
		}
		return store.getOrComputeIfAbsent(key, creator, RunningCassandra.class);
	}

	private static RunningCassandra start(List<Class<? extends CassandraBuilderConfigurator>> configurators) {
		CassandraBuilder builder = new CassandraBuilder();
		for (Class<? extends CassandraBuilderConfigurator> configurator : configurators) {
			builder.configure(ReflectionSupport.newInstance(configurator));
		}
		Cassandra cassandra = builder.build();
		cassandra.start();
		return new RunningCassandra(cassandra);
	}

	/**
	 * Stops Cassandra when JUnit closes the store that holds it.
	 */
	private static final class RunningCassandra implements AutoCloseable {

		private final Cassandra cassandra;

		private RunningCassandra(Cassandra cassandra) {
			this.cassandra = cassandra;
		}

		@Override
		public void close() {
			this.cassandra.stop();
		}

	}

}
