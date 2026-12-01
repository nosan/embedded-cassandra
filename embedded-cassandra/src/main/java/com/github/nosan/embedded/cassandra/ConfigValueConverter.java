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

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.nosan.embedded.cassandra.commons.Resource;

/**
 * Converts user-supplied configuration values (config properties and system properties)
 * into values that can be written to {@code cassandra.yaml} or passed on the command
 * line.
 * <ul>
 * <li>{@link Path} and {@link File} become normalized absolute path strings.</li>
 * <li>{@link URI} and {@link URL} become their string form.</li>
 * <li>{@link Resource} becomes an absolute path if it is backed by a file, otherwise its
 * URI/URL.</li>
 * <li>{@link InetAddress} becomes its IP address, without a reverse DNS lookup.</li>
 * <li>{@link Map}, {@link Collection} and arrays are converted recursively.</li>
 * <li>Any other value is returned as is.</li>
 * </ul>
 *
 * @author Dmytro Nosan
 */
final class ConfigValueConverter {

	/**
	 * Converts the given value.
	 * @param value the value to convert, may be {@code null}
	 * @return the converted value, or {@code null} if the value is {@code null}
	 * @throws IOException if a {@link Resource} cannot be resolved
	 */
	Object convert(Object value) throws IOException {
		if (value instanceof Path) {
			return ((Path) value).normalize().toAbsolutePath().toString();
		}
		if (value instanceof File) {
			return convert(((File) value).toPath());
		}
		if (value instanceof URI || value instanceof URL) {
			return value.toString();
		}
		if (value instanceof Resource) {
			return convertResource((Resource) value);
		}
		if (value instanceof InetAddress) {
			return ((InetAddress) value).getHostAddress();
		}
		if (value instanceof Map<?, ?>) {
			Map<Object, Object> result = new LinkedHashMap<>();
			for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
				result.put(entry.getKey(), convert(entry.getValue()));
			}
			return result;
		}
		if (value instanceof Collection<?>) {
			return convertAll((Collection<?>) value);
		}
		if (value instanceof Object[]) {
			List<Object> result = new ArrayList<>();
			for (Object element : (Object[]) value) {
				result.add(convert(element));
			}
			return result;
		}
		return value;
	}

	private Object convertResource(Resource resource) throws IOException {
		try {
			// a resource backed by a file (e.g. file:/..., or an exploded class path
			// entry)
			return convert(Paths.get(resource.toURI()));
		}
		catch (Exception ex) {
			// not a file, fall through
		}
		try {
			return convert(resource.toURI());
		}
		catch (IOException ex) {
			// URI is not available, fall through
		}
		return convert(resource.toURL());
	}

	private List<Object> convertAll(Collection<?> values) throws IOException {
		List<Object> result = new ArrayList<>();
		for (Object element : values) {
			result.add(convert(element));
		}
		return result;
	}

}
