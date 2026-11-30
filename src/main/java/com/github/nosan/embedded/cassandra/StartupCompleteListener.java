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

import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Detects the {@code Startup complete} message in Cassandra's output.
 *
 * @author Dmytro Nosan
 */
final class StartupCompleteListener implements Consumer<String> {

	private static final Pattern STARTUP_COMPLETE = Pattern.compile("Startup complete$", Pattern.CASE_INSENSITIVE);

	private volatile boolean complete;

	@Override
	public void accept(String line) {
		if (STARTUP_COMPLETE.matcher(line).find()) {
			this.complete = true;
		}
	}

	/**
	 * Whether Cassandra has reported that startup is complete.
	 *
	 * @return {@code true} if startup is complete
	 */
	boolean isComplete() {
		return this.complete;
	}

}
