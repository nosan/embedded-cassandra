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

package com.github.nosan.embedded.cassandra.commons;

import java.io.IOException;
import java.net.URI;
import java.net.URL;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests for the default methods of {@link Resource}.
 *
 * @author Dmytro Nosan
 */
class ResourceTests {

	private final Resource resource = mock(Resource.class, CALLS_REAL_METHODS);

	@Test
	void toUriConvertsUrl() throws IOException {
		when(this.resource.toURL()).thenReturn(new URL("http://localhost/cassandra.yaml"));
		assertThat(this.resource.toURI()).isEqualTo(URI.create("http://localhost/cassandra.yaml"));
	}

	@Test
	void toUriFailsForUrlThatIsNotValidUri() throws IOException {
		when(this.resource.toURL()).thenReturn(new URL("http://localhost/cassandra yaml"));
		assertThatThrownBy(this.resource::toURI).isInstanceOf(IOException.class)
			.hasMessageContaining("is not formatted strictly according to RFC2396");
	}

}
