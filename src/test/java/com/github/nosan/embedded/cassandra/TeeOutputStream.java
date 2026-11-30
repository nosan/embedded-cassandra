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

package com.github.nosan.embedded.cassandra;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Utility class to compose two streams.
 *
 * @author Dmytro Nosan
 */
public final class TeeOutputStream extends OutputStream {

	private final OutputStream original;

	private final OutputStream delegate;

	public TeeOutputStream(OutputStream original, OutputStream delegate) {
		this.original = original;
		this.delegate = delegate;
	}

	@Override
	public void write(int b) throws IOException {
		this.delegate.write(b);
		this.original.write(b);
	}

	@Override
	public void write(byte[] b) throws IOException {
		write(b, 0, b.length);
	}

	@Override
	public void write(byte[] b, int off, int len) throws IOException {
		this.delegate.write(b, off, len);
		this.original.write(b, off, len);
	}

	@Override
	public void flush() throws IOException {
		this.delegate.flush();
		this.original.flush();
	}

	@Override
	public void close() throws IOException {
		this.delegate.close();
		this.original.close();
	}

}
