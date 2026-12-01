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

/**
 * A single step that transforms a {@link CassandraConfiguration} before Cassandra starts,
 * e.g. merging user config properties or resolving random ports. Implementations must not
 * modify the given configuration; they return a new one instead.
 *
 * @author Dmytro Nosan
 * @see ConfigPropertiesMergeConfigurationProcessor
 * @see FreePortConfigurationProcessor
 * @see SeedStoragePortConfigurationProcessor
 */
@FunctionalInterface
interface CassandraConfigurationProcessor {

	/**
	 * Processes the given configuration.
	 * @param configuration the configuration to process
	 * @return the processed configuration (possibly the same instance if nothing changed)
	 * @throws IOException if an I/O error occurs
	 */
	CassandraConfiguration process(CassandraConfiguration configuration) throws IOException;

}
