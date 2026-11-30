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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * Keeps the most recent lines of Cassandra's output, used to explain startup failures.
 *
 * @author Dmytro Nosan
 */
final class RecentOutputCollector implements Consumer<String> {

	private final Deque<String> lines = new ArrayDeque<>();

	private final int capacity;

	/**
	 * Creates a new {@link RecentOutputCollector}.
	 *
	 * @param capacity the maximum number of lines to keep
	 */
	RecentOutputCollector(int capacity) {
		this.capacity = capacity;
	}

	@Override
	public synchronized void accept(String line) {
		if (this.lines.size() == this.capacity) {
			this.lines.removeFirst();
		}
		this.lines.addLast(line);
	}

	/**
	 * Gets the most recent lines, oldest first.
	 *
	 * @return a snapshot of the recent lines
	 */
	synchronized List<String> getLines() {
		return new ArrayList<>(this.lines);
	}

}
