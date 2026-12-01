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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.EventConditions;
import org.junit.platform.testkit.engine.TestExecutionResultConditions;

import com.github.nosan.embedded.cassandra.Cassandra;

/**
 * Integration tests that {@link EmbeddedCassandra} declared more than once on the same
 * class or method is rejected.
 *
 * @author Dmytro Nosan
 */
class DuplicateAnnotationIntegrationTests {

	@Test
	void failWhenClassHasTwoAnnotations() {
		assertFailure(TwoAnnotationsOnClass.class,
				"but class " + TwoAnnotationsOnClass.class.getName() + " has: @EmbeddedCassandra, @CustomCassandra");
	}

	@Test
	void failWhenSuperclassHasTwoAnnotations() {
		assertFailure(SubclassOfTwoAnnotations.class,
				"but class " + TwoAnnotationsOnClass.class.getName() + " has: @EmbeddedCassandra, @CustomCassandra");
	}

	@Test
	void failWhenMethodHasTwoAnnotations() {
		assertFailure(TwoAnnotationsOnMethod.class, "has: @EmbeddedCassandra, @CustomCassandra");
	}

	private static void assertFailure(Class<?> testClass, String message) {
		EngineTestKit.engine("junit-jupiter")
			.selectors(DiscoverySelectors.selectClass(testClass))
			.execute()
			.allEvents()
			.assertThatEvents()
			.haveExactly(1,
					EventConditions.event(EventConditions.finishedWithFailure(
							TestExecutionResultConditions.instanceOf(ExtensionConfigurationException.class),
							TestExecutionResultConditions.message((actual) -> actual.contains(message)))));
	}

	@EmbeddedCassandra
	@CustomCassandra
	static class TwoAnnotationsOnClass {

		@Test
		void test(Cassandra cassandra) {
		}

	}

	static class SubclassOfTwoAnnotations extends TwoAnnotationsOnClass {

	}

	static class TwoAnnotationsOnMethod {

		@Test
		@EmbeddedCassandra
		@CustomCassandra
		void test(Cassandra cassandra) {
		}

	}

}
