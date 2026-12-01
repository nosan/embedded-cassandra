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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default implementation of the {@link Cassandra} interface, which manages the lifecycle
 * of a Cassandra database instance, including its initialization, startup, shutdown, and
 * the destruction of its working directory.
 *
 * @author Dmytro Nosan
 */
class DefaultCassandra implements Cassandra {

	private static final Logger log = LoggerFactory.getLogger(DefaultCassandra.class);

	private final String name;

	private final Version version;

	private final boolean registerShutdownHook;

	private final Path workingDirectory;

	private final Set<WorkingDirectoryCustomizer> workingDirectoryCustomizers;

	private final WorkingDirectoryInitializer workingDirectoryInitializer;

	private final WorkingDirectoryDestroyer workingDirectoryDestroyer;

	private final Duration startupTimeout;

	private final Object lock = new Object();

	private final CassandraDatabaseFactory databaseFactory;

	private final Logger logger;

	private volatile boolean started = false;

	private volatile boolean running = false;

	private volatile Thread shutdownHookThread;

	private volatile CassandraDatabase database;

	private volatile Settings settings;

	DefaultCassandra(String name, Version version, Path workingDirectory, boolean registerShutdownHook,
			WorkingDirectoryInitializer workingDirectoryInitializer,
			WorkingDirectoryDestroyer workingDirectoryDestroyer, Duration startupTimeout,
			Set<WorkingDirectoryCustomizer> workingDirectoryCustomizers, CassandraDatabaseFactory databaseFactory,
			Logger logger) {
		this.name = name;
		this.version = version;
		this.startupTimeout = startupTimeout;
		this.workingDirectoryInitializer = workingDirectoryInitializer;
		this.registerShutdownHook = registerShutdownHook;
		this.workingDirectory = workingDirectory;
		this.workingDirectoryDestroyer = workingDirectoryDestroyer;
		this.databaseFactory = databaseFactory;
		this.workingDirectoryCustomizers = Collections.unmodifiableSet(workingDirectoryCustomizers);
		this.logger = logger;
	}

	@Override
	public synchronized void start() throws CassandraException {
		if (this.started) {
			return;
		}
		this.settings = null;
		this.running = false;
		this.database = null;
		log.info("Starting Cassandra '{}' (version {}) in '{}'", this.name, this.version, this.workingDirectory);
		long start = System.nanoTime();
		init();
		doStart();
		await();
		if (log.isInfoEnabled()) {
			double seconds = (System.nanoTime() - start) / 1e9;
			log.info("Cassandra '{}' started in {} s. {}", this.name, String.format(Locale.ROOT, "%.1f", seconds),
					describeNativeTransport(this.settings));
		}
		// if the database process exits on its own (e.g. crashes), clean up; ignore exits
		// of previous processes
		CassandraDatabase database = this.database;
		database.onExit().thenRun(() -> onExit(database));
	}

	@Override
	public synchronized void stop() throws CassandraException {
		if (!this.started) {
			return;
		}
		doStop(null);
	}

	@Override
	public synchronized Settings getSettings() {
		Settings settings = this.settings;
		if (settings == null) {
			throw new IllegalStateException("The getSettings() method was called but start() had not been called");
		}
		return settings;
	}

	@Override
	public boolean isRunning() {
		CassandraDatabase database = this.database;
		return this.running && (database != null && database.isAlive());
	}

	@Override
	public String getName() {
		return this.name;
	}

	@Override
	public Version getVersion() {
		return this.version;
	}

	@Override
	public Path getWorkingDirectory() {
		return this.workingDirectory;
	}

	@Override
	public String toString() {
		return "DefaultCassandra{" + "name='" + this.name + "', version='" + this.version + "'}";
	}

	private void init() {
		Version version = this.version;
		try {
			Files.createDirectories(this.workingDirectory);
			this.workingDirectoryInitializer.init(this.workingDirectory, version);
			for (WorkingDirectoryCustomizer workingDirectoryCustomizer : this.workingDirectoryCustomizers) {
				workingDirectoryCustomizer.customize(this.workingDirectory, version);
			}
			this.database = this.databaseFactory.create(this.workingDirectory);
		}
		catch (Exception ex) {
			destroyWorkingDirectory(ex);
			throw new CassandraException(String.format("Unable to initialize %s. Caused by: %s", this, ex), ex);
		}
	}

	private void doStart() {
		synchronized (this.lock) {
			try {
				this.started = true;
				addShutdownHook();
				this.database.start();
			}
			catch (Exception ex) {
				try {
					doStop(ex);
				}
				catch (Exception suppressed) {
					ex.addSuppressed(suppressed);
				}
				throw new CassandraException(String.format("Unable to start %s. Caused by: %s", this, ex), ex);
			}
		}
	}

	/**
	 * Stops Cassandra and destroys the working directory.
	 * @param failure the failure that stops Cassandra, or {@code null} for a normal stop
	 */
	private void doStop(Throwable failure) {
		synchronized (this.lock) {
			if (!this.started) {
				return;
			}
			CassandraDatabase database = this.database;
			if (database != null) {
				log.info("Stopping Cassandra '{}'...", this.name);
				try {
					database.stop();
				}
				catch (Exception ex) {
					throw new CassandraException(String.format("Unable to stop %s. Caused by: %s", this, ex), ex);
				}
			}
			destroyWorkingDirectory(failure);
			removeShutdownHook();
			this.started = false;
			this.running = false;
			this.database = null;
			if (database != null) {
				log.info("Cassandra '{}' stopped", this.name);
			}
		}
	}

	private void onExit(CassandraDatabase database) {
		synchronized (this.lock) {
			if (this.database == database) {
				log.warn("Cassandra '{}' exited unexpectedly. Cleaning up...", this.name);
				doStop(new CassandraException(String.format("%s exited unexpectedly", this), null));
			}
		}
	}

	private void await() {
		CassandraDatabase database = this.database;
		Duration timeout = this.startupTimeout;
		try (StartupMonitor monitor = new StartupMonitor(database)) {
			// a single consumer per stream: every line reaches both the logger and the
			// monitor, none is lost
			database.getStdOut().attach(line -> {
				this.logger.info(line);
				monitor.onStdOut(line);
			});
			database.getStdErr().attach(line -> {
				this.logger.error(line);
				monitor.onStdErr(line);
			});
			long start = System.nanoTime();
			long rem = timeout.toNanos();
			while (rem > 0 && database.isAlive() && !monitor.isComplete()) {
				Thread.sleep(Math.min(TimeUnit.NANOSECONDS.toMillis(rem) + 1, 100));
				rem = timeout.toNanos() - (System.nanoTime() - start);
			}
			if (!database.isAlive() || monitor.isFailed()) {
				StringBuilder message = new StringBuilder(String.format("'%s' is not alive.", database))
					.append(" Please see logs for more details.");
				List<String> errors = monitor.getErrors();
				if (!errors.isEmpty()) {
					message.append(String.format("%nErrors:%n%s", String.join(System.lineSeparator(), errors)));
				}
				message.append(
						String.format("%nOutput:%n%s", String.join(System.lineSeparator(), monitor.getRecentOutput())));
				throw new IOException(message.toString());
			}
			// the startup may complete while the timeout elapses during the last wait
			if (!monitor.isComplete()) {
				throw new IllegalStateException(
						String.format("%s couldn't be started within %sms", database, this.startupTimeout.toMillis()));
			}
			NativeTransport nativeTransport = monitor.getNativeTransport();
			this.settings = new DefaultSettings(database.getName(), database.getVersion(), nativeTransport.getAddress(),
					nativeTransport.isStarted(), nativeTransport.getPort(), nativeTransport.getSslPort(),
					database.getConfigurationFile(), database.getWorkingDirectory(), database.getJvmOptions(),
					database.getSystemProperties(), database.getEnvironmentVariables(), database.getConfigProperties());
			this.running = true;
		}
		catch (Exception ex) {
			try {
				doStop(ex);
			}
			catch (Exception suppressed) {
				ex.addSuppressed(suppressed);
			}
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new CassandraException(String.format("Unable to await %s. Caused by: %s", this, ex), ex);
		}
	}

	private static String describeNativeTransport(Settings settings) {
		if (!settings.isNativeTransportEnabled()) {
			return "Native transport is disabled";
		}
		StringBuilder message = new StringBuilder("Listening for CQL clients on ");
		message.append((settings.getAddress() != null) ? settings.getAddress().getHostAddress() : "<unknown>");
		if (settings.getPort() != null) {
			message.append(':').append(settings.getPort());
		}
		if (settings.getSslPort() != null) {
			message.append(" (SSL port: ").append(settings.getSslPort()).append(')');
		}
		return message.toString();
	}

	private void addShutdownHook() {
		if (this.registerShutdownHook && this.shutdownHookThread == null) {
			Thread thread = new Thread(() -> doStop(null), this.name + "-sh");
			Runtime.getRuntime().addShutdownHook(thread);
			this.shutdownHookThread = thread;
		}
	}

	private void removeShutdownHook() {
		Thread shutdownHookThread = this.shutdownHookThread;
		if (shutdownHookThread != null && shutdownHookThread != Thread.currentThread()) {
			try {
				Runtime.getRuntime().removeShutdownHook(shutdownHookThread);
				this.shutdownHookThread = null;
			}
			catch (Exception ex) {
				// If the virtual machine is already in the process of shutting down
			}
		}
	}

	private void destroyWorkingDirectory(Throwable failure) {
		try {
			this.workingDirectoryDestroyer.destroy(this.workingDirectory, this.version, failure);
		}
		catch (Exception ex) {
			log.error("Could not destroy working directory '{}'", this.workingDirectory, ex);
		}
	}

}
