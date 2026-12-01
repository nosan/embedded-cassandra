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

package com.github.nosan.embedded.cassandra.commons.web;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * Tests for the default methods of {@link HttpClient} and for
 * {@link HttpClient.BodySuppliers}.
 *
 * @author Dmytro Nosan
 */
class HttpClientTests {

	@Test
	void sendWithoutBody() throws IOException {
		HttpClient httpClient = mock(HttpClient.class, CALLS_REAL_METHODS);
		HttpRequest request = new HttpRequest(URI.create("http://localhost"));
		HttpResponse response = mock(HttpResponse.class);
		doReturn(response).when(httpClient).send(same(request), isNull());
		assertThat(httpClient.send(request)).isSameAs(response);
	}

	@Test
	void bodyFromBytes() throws IOException {
		assertThat(read(HttpClient.BodySuppliers.ofBytes(new byte[] { 1, 2 }).get())).containsExactly(1, 2);
	}

	@Test
	void bodyFromString() throws IOException {
		assertThat(read(HttpClient.BodySuppliers.ofString("body", StandardCharsets.UTF_16).get()))
			.isEqualTo("body".getBytes(StandardCharsets.UTF_16));
	}

	@Test
	void bodyIsReadableMoreThanOnce() throws IOException {
		var supplier = HttpClient.BodySuppliers.ofString("body");
		assertThat(read(supplier.get())).isEqualTo(read(supplier.get()));
	}

	@Test
	void bodyMustNotBeNull() {
		assertThatThrownBy(() -> HttpClient.BodySuppliers.ofBytes(null)).hasMessage("Body must not be null");
		assertThatThrownBy(() -> HttpClient.BodySuppliers.ofString(null)).hasMessage("Body must not be null");
		assertThatThrownBy(() -> HttpClient.BodySuppliers.ofString("body", null))
			.hasMessage("Charset must not be null");
	}

	private static byte[] read(InputStream inputStream) throws IOException {
		try (inputStream) {
			return inputStream.readAllBytes();
		}
	}

}
