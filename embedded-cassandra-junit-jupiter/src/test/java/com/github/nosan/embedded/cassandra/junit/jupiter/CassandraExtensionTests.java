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

package com.github.nosan.embedded.cassandra.junit.jupiter;

import java.lang.reflect.Parameter;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;

import com.github.nosan.embedded.cassandra.Cassandra;
import com.github.nosan.embedded.cassandra.Settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

/**
 * Tests for {@link CassandraExtension}.
 *
 * @author Dmytro Nosan
 */
class CassandraExtensionTests {

	private final CassandraExtension extension = new CassandraExtension();

	private final ExtensionContext context = mock(ExtensionContext.class);

	@Test
	void supportsCassandraAndSettingsParameters() throws Exception {
		assertThat(this.extension.supportsParameter(parameter(Cassandra.class), this.context)).isTrue();
		assertThat(this.extension.supportsParameter(parameter(Settings.class), this.context)).isTrue();
		assertThat(this.extension.supportsParameter(parameter(String.class), this.context)).isFalse();
	}

	@Test
	void failWithoutAnnotation() throws Exception {
		when(this.context.getTestMethod()).thenReturn(Optional.empty());
		doReturn(NotAnnotated.class).when(this.context).getRequiredTestClass();
		assertThatThrownBy(() -> this.extension.resolveParameter(parameter(Settings.class), this.context))
			.isInstanceOf(ExtensionConfigurationException.class)
			.hasMessageContaining("@EmbeddedCassandra is not present on")
			.hasMessageContaining(NotAnnotated.class.getName());
	}

	@Test
	void beforeAllDoesNothingForMethodScope() {
		doReturn(MethodScoped.class).when(this.context).getRequiredTestClass();
		this.extension.beforeAll(this.context);
		assertThat(mockingDetails(this.context).getInvocations()).hasSize(1);
	}

	@Test
	void composedAnnotationIsFound() {
		assertThat(CustomCassandra.class.getAnnotation(EmbeddedCassandra.class).configurator())
			.isEqualTo(CustomConfigurator.class);
	}

	private static ParameterContext parameter(Class<?> type) throws NoSuchMethodException {
		Parameter parameter = Parameters.class.getDeclaredMethod("method", type).getParameters()[0];
		ParameterContext parameterContext = mock(ParameterContext.class);
		when(parameterContext.getParameter()).thenReturn(parameter);
		return parameterContext;
	}

	static class NotAnnotated {

	}

	@EmbeddedCassandra(scope = EmbeddedCassandra.Scope.METHOD)
	static class MethodScoped {

	}

	@SuppressWarnings("unused")
	static class Parameters {

		void method(Cassandra cassandra) {
		}

		void method(Settings settings) {
		}

		void method(String string) {
		}

	}

}
