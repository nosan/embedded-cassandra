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

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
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
 * JUnit Jupiter extension that starts an embedded {@link Cassandra} for test classes and
 * test methods annotated with {@link EmbeddedCassandra @EmbeddedCassandra}, and resolves
 * {@link Cassandra} parameters.
 * <p>
 * Cassandra is kept in an {@link ExtensionContext.Store} that matches its
 * {@link EmbeddedCassandra#scope() scope}, and is stopped when JUnit closes that store.
 * <p>
 * A {@code @Nested} test class uses the annotation of its enclosing class, unless it is
 * annotated itself.
 *
 * @author Dmytro Nosan
 * @see EmbeddedCassandra
 * @since 5.1.0
 */
public final class CassandraExtension implements BeforeAllCallback, BeforeEachCallback, ParameterResolver {

	private static final Namespace NAMESPACE = Namespace.create(CassandraExtension.class);

	@Override
	public void beforeAll(ExtensionContext context) {
		// start a class or session Cassandra before the first test of the class
		findClassAnnotation(context).filter((annotation) -> annotation.scope() != EmbeddedCassandra.Scope.METHOD)
			.ifPresent((annotation) -> getCassandra(context, annotation.configurator(), annotation.scope()));
	}

	@Override
	public void beforeEach(ExtensionContext context) {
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
		// an annotation on the test method takes precedence over one on the test class,
		// and always starts Cassandra for that method only
		Optional<EmbeddedCassandra> methodAnnotation = context.getTestMethod()
			.flatMap(CassandraExtension::findAnnotation);
		if (methodAnnotation.isPresent()) {
			return getCassandra(context, methodAnnotation.get().configurator(), EmbeddedCassandra.Scope.METHOD);
		}
		EmbeddedCassandra classAnnotation = findClassAnnotation(context)
			.orElseThrow(() -> new ExtensionConfigurationException(
					"@EmbeddedCassandra is not present on " + context.getRequiredTestClass()));
		return getCassandra(context, classAnnotation.configurator(), classAnnotation.scope());
	}

	private static Cassandra getCassandra(ExtensionContext context,
			Class<? extends CassandraBuilderConfigurator> configurator, EmbeddedCassandra.Scope scope) {
		// a store also sees the values of its parent stores, up to the session store,
		// so the key includes the scope: otherwise a method or class Cassandra would
		// reuse a session one
		return getStore(context, scope).getOrComputeIfAbsent(new Key(scope, configurator),
				(key) -> start(key.configurator), RunningCassandra.class).cassandra;
	}

	/**
	 * Finds the annotation on the test class or, for a {@code @Nested} test class, on its
	 * enclosing classes.
	 */
	private static Optional<EmbeddedCassandra> findClassAnnotation(ExtensionContext context) {
		Class<?> testClass = context.getRequiredTestClass();
		checkDeclaredOnce(testClass);
		context.getEnclosingTestClasses().forEach(CassandraExtension::checkDeclaredOnce);
		return AnnotationSupport.findAnnotation(testClass, EmbeddedCassandra.class, context.getEnclosingTestClasses());
	}

	/**
	 * Fails if {@code @EmbeddedCassandra} is declared more than once, directly or via
	 * composed annotations, on the class, its interfaces or its superclasses, because
	 * only one of them could be used.
	 */
	private static void checkDeclaredOnce(Class<?> type) {
		for (Class<?> candidate = type; candidate != null
				&& candidate != Object.class; candidate = candidate.getSuperclass()) {
			checkDeclaredOnce((AnnotatedElement) candidate);
			for (Class<?> ifc : candidate.getInterfaces()) {
				checkDeclaredOnce(ifc);
			}
		}
	}

	private static void checkDeclaredOnce(AnnotatedElement element) {
		List<Annotation> declared = Arrays.stream(element.getDeclaredAnnotations())
			.filter((annotation) -> annotation instanceof EmbeddedCassandra
					|| AnnotationSupport.isAnnotated(annotation.annotationType(), EmbeddedCassandra.class))
			.collect(Collectors.toList());
		if (declared.size() > 1) {
			throw new ExtensionConfigurationException(String.format(
					"@EmbeddedCassandra must be declared only once, directly or via a composed annotation,"
							+ " but %s has: %s",
					element,
					declared.stream()
						.map((annotation) -> "@" + annotation.annotationType().getSimpleName())
						.collect(Collectors.joining(", "))));
		}
	}

	private static Optional<EmbeddedCassandra> findAnnotation(AnnotatedElement element) {
		checkDeclaredOnce(element);
		return AnnotationSupport.findAnnotation(element, EmbeddedCassandra.class);
	}

	/**
	 * Returns the store that holds Cassandra; JUnit closes it, and so stops Cassandra, at
	 * the end of the scope.
	 */
	private static Store getStore(ExtensionContext context, EmbeddedCassandra.Scope scope) {
		switch (scope) {
			case METHOD:
				return context.getStore(NAMESPACE);
			case CLASS:
				ExtensionContext classContext = context;
				while (classContext.getTestMethod().isPresent()) {
					classContext = classContext.getParent().orElseThrow();
				}
				return classContext.getStore(NAMESPACE);
			default:
				return context.getStore(StoreScope.LAUNCHER_SESSION, NAMESPACE);
		}
	}

	private static RunningCassandra start(Class<? extends CassandraBuilderConfigurator> configurator) {
		Cassandra cassandra = new CassandraBuilder().configure(ReflectionSupport.newInstance(configurator)).build();
		cassandra.start();
		return new RunningCassandra(cassandra);
	}

	/**
	 * Identifies a Cassandra in a store by its scope and configurator.
	 */
	private static final class Key {

		private final EmbeddedCassandra.Scope scope;

		private final Class<? extends CassandraBuilderConfigurator> configurator;

		private Key(EmbeddedCassandra.Scope scope, Class<? extends CassandraBuilderConfigurator> configurator) {
			this.scope = scope;
			this.configurator = configurator;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (other == null || getClass() != other.getClass()) {
				return false;
			}
			Key key = (Key) other;
			return this.scope == key.scope && this.configurator.equals(key.configurator);
		}

		@Override
		public int hashCode() {
			return Objects.hash(this.scope, this.configurator);
		}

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
