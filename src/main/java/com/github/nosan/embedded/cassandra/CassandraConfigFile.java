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
import java.io.InputStream;
import java.io.Writer;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import com.github.nosan.embedded.cassandra.commons.FileSystemResource;
import com.github.nosan.embedded.cassandra.commons.Resource;
import com.github.nosan.embedded.cassandra.commons.UrlResource;

/**
 * A Cassandra configuration file ({@code cassandra.yaml}) that can be read, and written
 * out with different properties. The source file itself is never modified.
 *
 * @author Dmytro Nosan
 */
final class CassandraConfigFile {

	private final Resource resource;

	private CassandraConfigFile(Resource resource) {
		this.resource = resource;
	}

	/**
	 * Creates a new {@link CassandraConfigFile} from the value of the
	 * {@code cassandra.config} system property.
	 * <p>
	 * The location can be a {@link Resource}, {@link Path}, {@link File}, {@link URL},
	 * {@link URI} or any object whose {@code toString()} is a valid URL. If it is
	 * {@code null}, {@code conf/cassandra.yaml} inside the working directory is used.
	 * @param workingDirectory the working directory
	 * @param location the configuration file location, may be {@code null}
	 * @return a new configuration file
	 * @throws MalformedURLException if the location cannot be converted to a URL
	 */
	static CassandraConfigFile of(Path workingDirectory, Object location) throws MalformedURLException {
		return new CassandraConfigFile(getResource(workingDirectory, location));
	}

	/**
	 * Reads the properties of this configuration file.
	 * @return the properties, never {@code null} (empty if the file is empty)
	 * @throws IOException if the file cannot be read
	 */
	@SuppressWarnings("unchecked")
	Map<String, Object> read() throws IOException {
		try (InputStream is = this.resource.getInputStream()) {
			Map<String, Object> properties = new Yaml().loadAs(is, Map.class);
			return (properties != null) ? properties : new LinkedHashMap<>(0);
		}
	}

	/**
	 * Writes the given properties as YAML to a new file in the given directory. The new
	 * file name ends with the name of this configuration file, e.g.
	 * {@code 123456-cassandra.yaml}.
	 * @param directory the directory to create the file in
	 * @param properties the properties to write
	 * @return the created file
	 * @throws IOException if the file cannot be written
	 */
	Path writeTo(Path directory, Map<String, Object> properties) throws IOException {
		Path file = Files.createTempFile(directory, "", "-" + this.resource.getFileName().orElse("cassandra.yaml"));
		DumperOptions dumperOptions = new DumperOptions();
		dumperOptions.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
		try (Writer writer = Files.newBufferedWriter(file)) {
			new Yaml(dumperOptions).dump(properties, writer);
		}
		return file;
	}

	private static Resource getResource(Path workingDirectory, Object location) throws MalformedURLException {
		if (location instanceof Resource) {
			return (Resource) location;
		}
		if (location instanceof Path) {
			return new FileSystemResource(((Path) location).toAbsolutePath());
		}
		if (location instanceof File) {
			return new FileSystemResource((File) location);
		}
		if (location instanceof URL) {
			return new UrlResource((URL) location);
		}
		if (location instanceof URI) {
			return new UrlResource(((URI) location).toURL());
		}
		if (location != null) {
			return new UrlResource(new URL(location.toString()));
		}
		return new FileSystemResource(workingDirectory.resolve("conf/cassandra.yaml"));
	}

}
