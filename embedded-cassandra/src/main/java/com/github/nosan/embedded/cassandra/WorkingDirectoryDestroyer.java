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
import java.nio.file.Path;
import java.util.Objects;

import com.github.nosan.embedded.cassandra.commons.FileUtils;

/**
 * A strategy to clean up the working directory after Cassandra has stopped or failed to
 * start: delete everything ({@link #deleteAll()}, the default), delete only some paths
 * ({@link #deleteOnly(String...)}), keep everything ({@link #doNothing()}), or keep
 * everything only if Cassandra failed ({@link #keepOnFailure()}, useful to inspect logs
 * after a failure).
 *
 * @author Dmytro Nosan
 * @see #deleteAll()
 * @see #deleteOnly(String...)
 * @see #doNothing()
 * @see #keepOnFailure()
 * @see #keepOnFailure(WorkingDirectoryDestroyer)
 * @since 4.0.0
 */
@FunctionalInterface
public interface WorkingDirectoryDestroyer {

	/**
	 * Completely deletes the working directory.
	 * @return A new working directory destroyer
	 */
	static WorkingDirectoryDestroyer deleteAll() {
		return (workingDirectory, version) -> FileUtils.delete(workingDirectory);
	}

	/**
	 * Deletes the specified paths in the working directory.
	 * @param paths Paths within the working directory to delete (e.g., {@code lib},
	 * {@code bin}, {@code tools}, {@code conf/cassandra.yaml})
	 * @return A new working directory destroyer
	 * @throws NullPointerException If the paths or any of their elements are {@code null}
	 * @throws IllegalArgumentException If any path points outside the working directory
	 */
	static WorkingDirectoryDestroyer deleteOnly(String... paths) {
		Objects.requireNonNull(paths, "Paths must not be null");
		for (String path : paths) {
			Objects.requireNonNull(path, "Path must not be null");
		}
		return (workingDirectory, version) -> {
			Objects.requireNonNull(workingDirectory, "Working directory must not be null");
			Objects.requireNonNull(version, "Version must not be null");
			Path directory = workingDirectory.toAbsolutePath().normalize();
			for (String path : paths) {
				Path normalizedPath = directory.resolve(path).normalize();
				if (!normalizedPath.startsWith(directory)) {
					throw new IllegalArgumentException(
							"Path: '" + path + "' is outside the directory: '" + workingDirectory + "'");
				}
				FileUtils.delete(normalizedPath);
			}
		};
	}

	/**
	 * Does nothing to the working directory. In other words, leaves it as it is.
	 * @return A new working directory destroyer
	 */
	static WorkingDirectoryDestroyer doNothing() {
		return (workingDirectory, version) -> {
		};
	}

	/**
	 * Keeps the working directory as it is if Cassandra failed (it could not be
	 * initialized or started, or it exited unexpectedly), so that its logs
	 * ({@code logs/system.log}) and configuration can be inspected; otherwise, deletes it
	 * completely, like {@link #deleteAll()}.
	 * @return A new working directory destroyer
	 * @see #keepOnFailure(WorkingDirectoryDestroyer)
	 * @since 5.1.0
	 */
	static WorkingDirectoryDestroyer keepOnFailure() {
		return keepOnFailure(deleteAll());
	}

	/**
	 * Keeps the working directory as it is if Cassandra failed (it could not be
	 * initialized or started, or it exited unexpectedly), so that its logs
	 * ({@code logs/system.log}) and configuration can be inspected; otherwise, delegates
	 * to the given destroyer.
	 * <p>
	 * For example, {@code keepOnFailure(deleteAll())} deletes the working directory after
	 * a normal stop only.
	 * @param destroyer the destroyer to use if Cassandra did not fail
	 * @return A new working directory destroyer
	 * @throws NullPointerException If the destroyer is {@code null}
	 * @since 5.1.0
	 */
	static WorkingDirectoryDestroyer keepOnFailure(WorkingDirectoryDestroyer destroyer) {
		Objects.requireNonNull(destroyer, "Destroyer must not be null");
		return new WorkingDirectoryDestroyer() {

			@Override
			public void destroy(Path workingDirectory, Version version) throws IOException {
				destroyer.destroy(workingDirectory, version);
			}

			@Override
			public void destroy(Path workingDirectory, Version version, Throwable failure) throws IOException {
				if (failure != null) {
					return;
				}
				destroyer.destroy(workingDirectory, version);
			}

		};
	}

	/**
	 * Destroys the working directory based on the implemented strategy.
	 * @param workingDirectory The working directory
	 * @param version The Cassandra version
	 * @throws IOException If an I/O error occurs
	 */
	void destroy(Path workingDirectory, Version version) throws IOException;

	/**
	 * Destroys the working directory, knowing why Cassandra stopped: the failure if it
	 * could not be initialized or started, or exited unexpectedly, or {@code null} if it
	 * was stopped normally.
	 * <p>
	 * This is the method Cassandra calls. By default, it ignores {@code failure} and
	 * delegates to {@link #destroy(Path, Version)}.
	 * @param workingDirectory The working directory
	 * @param version The Cassandra version
	 * @param failure the failure that stopped Cassandra, or {@code null} if it was
	 * stopped normally
	 * @throws IOException If an I/O error occurs
	 * @since 5.1.0
	 */
	default void destroy(Path workingDirectory, Version version, Throwable failure) throws IOException {
		destroy(workingDirectory, version);
	}

}
