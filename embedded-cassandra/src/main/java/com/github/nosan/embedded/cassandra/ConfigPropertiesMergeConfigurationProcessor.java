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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Merges user config properties (as set via
 * {@link CassandraBuilder#addConfigProperty(String, Object)}) into the properties loaded
 * from {@code cassandra.yaml}.
 * <p>
 * A property name may use dot notation to address nested properties, e.g.
 * {@code client_encryption_options.enabled} updates the {@code enabled} key inside the
 * {@code client_encryption_options} map. Missing intermediate maps are created. A period
 * that is part of a key can be escaped with a backslash ({@code a\.b}), and a literal
 * backslash preceding a period can be escaped with another backslash ({@code a\\.b}).
 * <p>
 * Values are merged the way Helm merges values:
 * <ul>
 * <li>only the property name is a path; keys inside a map value are literal keys;</li>
 * <li>a map value is deep-merged into an existing map, key by key;</li>
 * <li>any other value (including a list) replaces the existing value;</li>
 * <li>a {@code null} value removes the key, also inside a map value.</li>
 * </ul>
 * The original properties are never modified: maps along the property path are copied.
 *
 * @author Dmytro Nosan
 */
final class ConfigPropertiesMergeConfigurationProcessor implements CassandraConfigurationProcessor {

	private final Map<String, Object> properties;

	private final ConfigValueConverter converter;

	/**
	 * Creates a new {@link ConfigPropertiesMergeConfigurationProcessor}.
	 * @param properties the properties to merge
	 * @param converter the converter applied to property values
	 */
	ConfigPropertiesMergeConfigurationProcessor(Map<String, Object> properties, ConfigValueConverter converter) {
		this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
		this.converter = converter;
	}

	@Override
	public CassandraConfiguration process(CassandraConfiguration configuration) throws IOException {
		Map<String, Object> configProperties = configuration.getConfigProperties();
		for (Map.Entry<String, Object> entry : this.properties.entrySet()) {
			Object value = this.converter.convert(entry.getValue());
			configProperties = withProperty(configProperties, entry.getKey(), null, entry.getKey(), value);
		}
		return configuration.withConfigProperties(configProperties);
	}

	/**
	 * Returns a copy of {@code target} with the given property set (or removed, if
	 * {@code value} is {@code null}).
	 * @param target the properties to start from (not modified)
	 * @param fullName the full property name, used in error messages
	 * @param parentName the name of the parent property, used in error messages
	 * @param name the (possibly dotted) property name relative to {@code target}
	 * @param value the property value
	 * @return a new map containing the property
	 */
	@SuppressWarnings("unchecked")
	private Map<String, Object> withProperty(Map<String, Object> target, String fullName, String parentName,
			String name, Object value) {
		PropertyName propertyName = new PropertyName(name);
		String key = propertyName.getKey();
		if (key.isEmpty()) {
			throw new IllegalArgumentException(
					propertyName.hasNested() ? String.format("Config property: '%s' is invalid", fullName)
							: "Config property must not be empty");
		}
		Object existing = target.get(key);
		Map<String, Object> result = new LinkedHashMap<>(target);
		if (propertyName.hasNested()) {
			if (existing == null && value == null) {
				// nothing to remove
				return result;
			}
			if (existing != null && !(existing instanceof Map)) {
				if (value == null) {
					// nothing to remove
					return result;
				}
				throw new IllegalArgumentException(String.format(
						"Config property: '%s: %s'" + " cannot be set. Property: '%s.%s' has a type: '%s'"
								+ " and it cannot have nested properties.",
						fullName, value, parentName, key, existing.getClass().getCanonicalName()));
			}
			Map<String, Object> parent = (existing != null) ? (Map<String, Object>) existing : Collections.emptyMap();
			result.put(key, withProperty(parent, fullName, key, propertyName.getNested(), value));
			return result;
		}
		if (value == null) {
			result.remove(key);
		}
		else {
			result.put(key, merge(existing, value));
		}
		return result;
	}

	/**
	 * Merges {@code value} into {@code existing}. A map value is deep-merged into
	 * {@code existing} (or into an empty map, if {@code existing} is not a map) by its
	 * literal keys, and its {@code null} entries remove the corresponding keys. Any other
	 * value replaces {@code existing}.
	 * @param existing the existing value (not modified)
	 * @param value the new value, not {@code null}
	 * @return the merged value
	 */
	private Object merge(Object existing, Object value) {
		if (!(value instanceof Map)) {
			return value;
		}
		Map<Object, Object> result = new LinkedHashMap<>();
		if (existing instanceof Map) {
			result.putAll((Map<?, ?>) existing);
		}
		for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
			if (entry.getValue() == null) {
				result.remove(entry.getKey());
			}
			else {
				result.put(entry.getKey(), merge(result.get(entry.getKey()), entry.getValue()));
			}
		}
		return result;
	}

	/**
	 * A property name split at the first unescaped period into a key and an optional
	 * nested name.
	 */
	private static final class PropertyName {

		private final String key;

		private final String nested;

		PropertyName(String name) {
			String unescaped = name;
			int index = -1;
			// find the first unescaped '.', unescaping the backslashes in front of every
			// '.' visited along the way
			while ((index = unescaped.indexOf('.', index + 1)) != -1) {
				int backslashes = countPrecedingBackslashes(unescaped, index);
				String prefix = unescaped.substring(index - backslashes, index).replace("\\\\", "\\");
				unescaped = unescaped.substring(0, index - backslashes) + prefix + unescaped.substring(index);
				index -= (backslashes / 2);
				if (backslashes % 2 == 0) {
					break;
				}
				// odd number of backslashes: the '.' is escaped; drop the escaping
				// backslash and keep looking
				unescaped = unescaped.substring(0, index - 1) + unescaped.substring(index);
				index--;
			}
			this.key = (index != -1) ? unescaped.substring(0, index) : unescaped;
			this.nested = (index != -1) ? unescaped.substring(index + 1) : null;
		}

		String getKey() {
			return this.key;
		}

		String getNested() {
			return this.nested;
		}

		boolean hasNested() {
			return this.nested != null;
		}

		private int countPrecedingBackslashes(String name, int index) {
			int backslashes = 0;
			for (int i = index - 1; i >= 0 && name.charAt(i) == '\\'; i--) {
				backslashes++;
			}
			return backslashes;
		}

	}

}
