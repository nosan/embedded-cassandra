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

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * UnixCassandraDatabase is implementation of {@link AbstractCassandraDatabase} that
 * provides management for a Cassandra database process specifically tailored for
 * Unix-like environments.
 *
 * @author Dmytro Nosan
 */
class UnixCassandraDatabase extends AbstractCassandraDatabase {

	private static final Logger log = LoggerFactory.getLogger(UnixCassandraDatabase.class);

	private static final List<String> CASSANDRA_DIRECTORIES = List.of("CASSANDRA_HOME", "CASSANDRA_CONF",
			"CASSANDRA_INCLUDE", "CASSANDRA_LOG_DIR");

	UnixCassandraDatabase(String name, Version version, Path configurationFile, Path workingDirectory,
			Map<String, String> environmentVariables, Map<String, Object> configProperties,
			Map<String, String> systemProperties, Set<String> jvmOptions) {
		super(name, version, configurationFile, workingDirectory, environmentVariables, configProperties,
				systemProperties, jvmOptions);
	}

	@Override
	protected ProcessWrapper doStart() throws IOException {
		ProcessBuilder processBuilder = new ProcessBuilder();
		processBuilder.directory(getWorkingDirectory().toFile());
		configureEnvironment(processBuilder.environment());
		Path executable = getWorkingDirectory().resolve("bin/cassandra");
		if (!Files.exists(executable)) {
			throw new FileNotFoundException(String.format("%s does not exist", executable));
		}
		setExecutable(executable);
		List<String> command = new ArrayList<>();
		command.add(executable.toString());
		command.add("-R");
		command.add("-f");
		return start(getName(), processBuilder.command(command));
	}

	@Override
	protected void doStop(ProcessWrapper process) throws IOException {
		ProcessBuilder processBuilder = new ProcessBuilder();
		processBuilder.directory(getWorkingDirectory().toFile());
		configureEnvironment(processBuilder.environment());
		long pid = process.getPid();
		if (pid > 0) {
			if (kill(processBuilder, pid) == 0 && process.waitFor(10, TimeUnit.SECONDS)) {
				return;
			}
			log.warn("[{}] Process {} did not stop gracefully within 10 seconds. Sending SIGKILL...", getName(), pid);
			if (sigkill(processBuilder, pid) == 0 && process.waitFor(10, TimeUnit.SECONDS)) {
				return;
			}
			log.warn("[{}] Process {} could not be killed. Destroying it...", getName(), pid);
		}
		process.destroy();
	}

	void configureEnvironment(Map<String, String> environment) {
		// inherited ones would point Cassandra at another installation
		CASSANDRA_DIRECTORIES.forEach(environment.keySet()::remove);
		environment.putAll(getEnvironmentVariables());
	}

	void setExecutable(Path executable) throws IOException {
		if (!Files.isExecutable(executable)) {
			Set<PosixFilePermission> permissions = new LinkedHashSet<>(Files.getPosixFilePermissions(executable));
			permissions.add(PosixFilePermission.OWNER_EXECUTE);
			permissions.add(PosixFilePermission.GROUP_EXECUTE);
			permissions.add(PosixFilePermission.OTHERS_EXECUTE);
			Files.setPosixFilePermissions(executable, permissions);
		}
	}

	ProcessWrapper start(String name, ProcessBuilder processBuilder) throws IOException {
		log.info("[{}] Executing: {}", name, String.join(" ", processBuilder.command()));
		return new DefaultProcessWrapper(name, processBuilder.start());
	}

	int exec(String name, ProcessBuilder processBuilder) throws IOException {
		ProcessWrapper process = start(name, processBuilder);
		process.getStdOut().attach(log::info);
		process.getStdErr().attach(log::error);
		return process.waitFor();
	}

	private int kill(ProcessBuilder processBuilder, long pid) throws IOException {
		String name = getName() + ":kill";
		List<String> command = new ArrayList<>();
		command.add("kill");
		command.add("-SIGINT");
		command.add(Long.toString(pid));
		return exec(name, processBuilder.command(command));
	}

	private int sigkill(ProcessBuilder processBuilder, long pid) throws IOException {
		String name = getName() + ":kill";
		List<String> command = new ArrayList<>();
		command.add("kill");
		command.add("-SIGKILL");
		command.add(Long.toString(pid));
		return exec(name, processBuilder.command(command));
	}

}
