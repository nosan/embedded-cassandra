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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Collects all lines Cassandra writes to its standard error stream.
 *
 * @author Dmytro Nosan
 */
final class ErrorOutputCollector implements Consumer<String> {

	private final List<String> lines = new CopyOnWriteArrayList<>();

	@Override
	public void accept(String line) {
		this.lines.add(line);
	}

	/**
	 * Gets the collected lines.
	 *
	 * @return a snapshot of the collected lines
	 */
	List<String> getLines() {
		return new ArrayList<>(this.lines);
	}

}
