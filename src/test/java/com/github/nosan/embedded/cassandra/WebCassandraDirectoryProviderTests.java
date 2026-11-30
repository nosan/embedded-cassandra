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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sun.net.httpserver.HttpServer;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.nosan.embedded.cassandra.WebCassandraDirectoryProvider.CassandraPackage;
import com.github.nosan.embedded.cassandra.commons.ClassPathResource;
import com.github.nosan.embedded.cassandra.commons.FileUtils;
import com.github.nosan.embedded.cassandra.commons.StreamUtils;
import com.github.nosan.embedded.cassandra.commons.function.IOSupplier;
import com.github.nosan.embedded.cassandra.commons.web.HttpClient;
import com.github.nosan.embedded.cassandra.commons.web.HttpHeaders;
import com.github.nosan.embedded.cassandra.commons.web.HttpRequest;
import com.github.nosan.embedded.cassandra.commons.web.HttpResponse;
import com.github.nosan.embedded.cassandra.commons.web.JdkHttpClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

/**
 * Tests for {@link WebCassandraDirectoryProvider}.
 *
 * @author Dmytro Nosan
 */
class WebCassandraDirectoryProviderTests {

	private static HttpServer httpServer;

	private static JdkHttpClient httpClient;

	private final ByteArrayOutputStream out = new ByteArrayOutputStream();

	private final ByteArrayOutputStream err = new ByteArrayOutputStream();

	private PrintStream stdout;

	private PrintStream stderr;

	private WebCassandraDirectoryProvider directoryProvider;

	@BeforeAll
	static void beforeAll() throws IOException {
		httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		httpServer.createContext("/", exchange -> {
			String uri = exchange.getRequestURI().toString();
			ClassPathResource resource = new ClassPathResource(uri.substring(uri.lastIndexOf('/')));
			long size = Files.size(Paths.get(resource.toURI()));
			exchange.sendResponseHeaders(200, size);
			try (InputStream inputStream = resource.getInputStream()) {
				StreamUtils.copy(inputStream, exchange.getResponseBody());
			}
			finally {
				exchange.close();
			}
		});
		httpServer.setExecutor(Executors.newCachedThreadPool());
		httpServer.start();
		httpClient = new JdkHttpClient(Duration.ofSeconds(5), Duration.ofSeconds(5));
	}

	@AfterAll
	static void afterAll() {
		HttpServer server = httpServer;
		if (server != null) {
			server.stop(0);
			((ExecutorService) server.getExecutor()).shutdown();
		}
	}

	@BeforeEach
	void setUp(@TempDir Path root) {
		this.directoryProvider = spy(new WebCassandraDirectoryProvider(httpClient, root));
		this.stdout = System.out;
		this.stderr = System.err;
		System.setOut(new PrintStream(new TeeOutputStream(System.out, this.out)));
		System.setErr(new PrintStream(new TeeOutputStream(System.err, this.err)));
	}

	@AfterEach
	void tearDown() {
		System.setOut(this.stdout);
		System.setErr(this.stderr);
	}

	@RepeatedTest(10)
	void parallelDownloadAndExtract() throws Exception {
		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				Collections.singletonMap("SHA-512", URI.create(
						String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha512", getBaseUri(), version)))));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		CountDownLatch l1 = new CountDownLatch(1);
		Callable<Path> callable = () -> {
			l1.await();
			return this.directoryProvider.getDirectory(version);
		};
		List<Future<Path>> futures = new ArrayList<>();
		ExecutorService executorService = Executors.newFixedThreadPool(2);
		List<Path> directories = new ArrayList<>();
		try {
			for (int i = 0; i < 5; i++) {
				futures.add(executorService.submit(callable));
			}
			l1.countDown();
			for (Future<Path> future : futures) {
				directories.add(future.get());
			}
			for (Path directory : directories) {
				assertDirectory(directory);
			}
			assertThat(this.out.toString()).containsOnlyOnce("Downloading");
			assertThat(this.out.toString()).containsOnlyOnce("Extracting");
		}
		finally {
			executorService.shutdown();
		}

	}

	@Test
	void failNoPackages() {
		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		assertThatThrownBy(() -> this.directoryProvider.getDirectory(version)).hasStackTraceContaining("No Packages");
	}

	@Test
	void failDownloadAndExtract() {

		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		Map<String, URI> checksums = new LinkedHashMap<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s.tgz", getBaseUri(), version)), checksums));
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s.tgz", getBaseUri(), version)), checksums));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		assertThatThrownBy(() -> this.directoryProvider.getDirectory(version))
			.hasStackTraceContaining(" Could not download a file");

	}

	@Test
	void failToMoveDownloadedShouldBeCopy(@TempDir Path root) throws IOException {
		Version version = Version.parse("4.0.1");

		Files.createDirectories(root.resolve(".embedded-cassandra")
			.resolve(version.toString())
			.resolve(String.format("apache-cassandra-%s", version)));

		List<CassandraPackage> packages = new ArrayList<>();
		Map<String, URI> checksums = new LinkedHashMap<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				checksums));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		Path directory = this.directoryProvider.getDirectory(version);

		assertDirectory(directory);

		assertThat(this.out.toString()).contains("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("Verifying checksum");
		assertThat(this.out.toString()).contains("No checksum defined for");
		assertThat(this.out.toString()).contains("100%");
	}

	@Test
	void failAndThenDownload() throws IOException {

		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		Map<String, URI> checksums = new LinkedHashMap<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s.tgz", getBaseUri(), version)), checksums));
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				checksums));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		Path directory = this.directoryProvider.getDirectory(version);

		assertDirectory(directory);

		assertThat(this.out.toString()).contains("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("Verifying checksum");
		assertThat(this.out.toString()).contains("No checksum defined for");
		assertThat(this.out.toString()).contains("100%");

	}

	@Test
	void downloadAndExtractSha1() throws IOException {

		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		Map<String, URI> checksums = new LinkedHashMap<>();
		checksums.put("SHA-256",
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha256", getBaseUri(), version)));
		checksums.put("SHA-1",
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha1", getBaseUri(), version)));
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				checksums));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		Path directory = this.directoryProvider.getDirectory(version);

		assertDirectory(directory);

		assertThat(this.out.toString()).contains("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("Verifying checksum");
		assertThat(this.out.toString()).contains("Checksums are identical");
		assertThat(this.out.toString()).contains("100%");
	}

	@Test
	void downloadAndExtractChecksumsAreNotPresent() throws IOException {
		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				new LinkedHashMap<>()));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		Path directory = this.directoryProvider.getDirectory(version);
		assertDirectory(directory);

		assertThat(this.out.toString()).contains("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("No checksum defined for");
		assertThat(this.out.toString()).contains("100%");
	}

	@Test
	void downloadAndExtractFailChecksumMismatch() {
		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				Collections.singletonMap("SHA-512", URI
					.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha1", getBaseUri(), version)))));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		assertThatThrownBy(() -> this.directoryProvider.getDirectory(version))
			.hasStackTraceContaining("Checksum mismatch");

		assertThat(this.out.toString()).doesNotContain("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("Verifying checksum");
		assertThat(this.out.toString()).contains("100%");
		assertThat(this.out.toString()).doesNotContain("Checksums are identical");
	}

	@Test
	void downloadAndExtractCouldNotDownloadChecksum() throws IOException {
		Version version = Version.parse("4.0.1");

		List<CassandraPackage> packages = new ArrayList<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				Collections.singletonMap("SHA-256", URI.create(
						String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha256", getBaseUri(), version)))));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		Path directory = this.directoryProvider.getDirectory(version);
		assertDirectory(directory);

		assertThat(this.out.toString()).contains("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("Verifying checksum");
		assertThat(this.out.toString()).contains("100%");
		assertThat(this.out.toString()).doesNotContain("Checksums are identical");
		assertThat(this.out.toString()).contains("No checksum downloaded for");
	}

	@Test
	void directoryPresentJustReturn(@TempDir Path root) throws IOException {
		this.directoryProvider = spy(new WebCassandraDirectoryProvider(httpClient, root));
		Version version = Version.parse("4.0.1");
		Path expected = Files.createDirectories(root.resolve(".embedded-cassandra")
			.resolve(version.toString())
			.resolve(String.format("apache-cassandra-%s", version)));

		Files.createDirectories(root.resolve(".embedded-cassandra").resolve(version.toString()).resolve(".success"));

		Path actual = this.directoryProvider.getDirectory(version);

		assertThat(actual).isEqualTo(expected);
		assertThat(this.out.toString()).doesNotContain("Extracting");
		assertThat(this.out.toString()).doesNotContain("Downloading");
		assertThat(this.out.toString()).doesNotContain("Verifying checksum");
		assertThat(this.out.toString()).doesNotContain("Checksums are identical");
	}

	@Test
	void failToLock() throws IOException {
		doReturn(false).when(this.directoryProvider).tryLock(any());

		assertThatThrownBy(() -> this.directoryProvider.getDirectory(Version.parse("4.0.1")))
			.hasStackTraceContaining(" File lock could not be acquire");
	}

	@Test
	void construct1() {
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider();
		assertThat(wcdp).extracting("httpClient").isInstanceOf(JdkHttpClient.class);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.proxy", null);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.readTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.connectTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", Paths.get(System.getProperty("user.home")));
	}

	@Test
	void construct2() {
		JdkHttpClient httpClient = new JdkHttpClient();
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider(httpClient);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient", httpClient);
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", Paths.get(System.getProperty("user.home")));
	}

	@Test
	void construct3(@TempDir Path dir) {
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider(dir);
		assertThat(wcdp).extracting("httpClient").isInstanceOf(JdkHttpClient.class);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.proxy", null);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.readTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.connectTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", dir);
	}

	@Test
	void defaultPackagesPointToApacheServers() {
		Version version = Version.parse("5.0.4");
		List<CassandraPackage> packages = new WebCassandraDirectoryProvider(httpClient, Paths.get("target"))
			.getCassandraPackages(version);

		assertThat(packages).hasSize(2);
		assertThat(packages).extracting(CassandraPackage::getName).containsOnly("apache-cassandra-5.0.4-bin.tar.gz");
		assertThat(packages).extracting(CassandraPackage::getUri)
			.containsExactly(
					URI.create("https://downloads.apache.org/cassandra/5.0.4/apache-cassandra-5.0.4-bin.tar.gz"),
					URI.create("https://archive.apache.org/dist/cassandra/5.0.4/apache-cassandra-5.0.4-bin.tar.gz"));
		CassandraPackage cassandraPackage = packages.get(0);
		assertThat(cassandraPackage.getChecksums()).containsExactly(
				Map.entry("SHA-512", URI.create(cassandraPackage.getUri() + ".sha512")),
				Map.entry("SHA-256", URI.create(cassandraPackage.getUri() + ".sha256")),
				Map.entry("SHA-1", URI.create(cassandraPackage.getUri() + ".sha1")),
				Map.entry("MD5", URI.create(cassandraPackage.getUri() + ".md5")));
	}

	@Test
	void constructorRejectsNullArguments(@TempDir Path root) {
		assertThatNullPointerException().isThrownBy(() -> new WebCassandraDirectoryProvider(null, root))
			.withMessage("HTTP Client must not be null");
		assertThatNullPointerException().isThrownBy(() -> new WebCassandraDirectoryProvider(httpClient, null))
			.withMessage("Download Directory must not be null");
	}

	@Test
	void getDirectoryRejectsNullVersion() {
		assertThatNullPointerException().isThrownBy(() -> this.directoryProvider.getDirectory(null))
			.withMessage("Version must not be null");
	}

	@Test
	void cassandraPackageRejectsInvalidArguments() {
		URI uri = URI.create("http://localhost/apache-cassandra-4.0.1-bin.tar.gz");
		Map<String, URI> checksums = Collections.emptyMap();
		assertThatNullPointerException().isThrownBy(() -> new CassandraPackage(null, uri, checksums))
			.withMessage("Name must not be null");
		assertThatNullPointerException().isThrownBy(() -> new CassandraPackage("name", null, checksums))
			.withMessage("URI must not be null");
		assertThatNullPointerException().isThrownBy(() -> new CassandraPackage("name", uri, null))
			.withMessage("Checksums must not be null");
		assertThatIllegalArgumentException().isThrownBy(() -> new CassandraPackage(" ", uri, checksums))
			.withMessage("Name must not be empty");
	}

	@Test
	void cassandraPackageChecksumsAreUnmodifiable() {
		Map<String, URI> checksums = new LinkedHashMap<>();
		CassandraPackage cassandraPackage = new CassandraPackage("name", URI.create("http://localhost/name"),
				checksums);
		assertThatThrownBy(() -> cassandraPackage.getChecksums().put("MD5", URI.create("http://localhost/md5")))
			.isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void reuseDirectoryWithoutDownloadingAgain(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", createCassandraArchive(version));
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		Path first = provider.getDirectory(version);
		Path second = provider.getDirectory(version);

		assertThat(second).isEqualTo(first);
		assertDirectory(second);
		assertThat(client.getRequests()).containsExactly(uri("archive.tar.gz"));
	}

	@Test
	void deleteTemporaryFilesAfterSuccessfulDownload(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", createCassandraArchive(version));
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		provider.getDirectory(version);

		assertThat(list(root.resolve(".embedded-cassandra").resolve("4.0.1"))).containsExactlyInAnyOrder(".lock",
				".success", "apache-cassandra-4.0.1");
	}

	@Test
	void deleteTemporaryFilesAfterFailedDownload(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", createArchive("README.txt"));
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		assertThatThrownBy(() -> provider.getDirectory(version)).isInstanceOf(IOException.class);

		assertThat(list(root.resolve(".embedded-cassandra").resolve("4.0.1"))).containsExactly(".lock");
	}

	@Test
	void failWhenArchiveDoesNotContainCassandra(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", createArchive("apache-cassandra-4.0.1/bin/", "apache-cassandra-4.0.1/conf/"));
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		assertThatThrownBy(() -> provider.getDirectory(version))
			.hasStackTraceContaining("Could not find Apache Cassandra directory");
	}

	@Test
	void reportAllFailedPackages(@TempDir Path root) {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("first.tar.gz", Collections.emptyMap()), packageOf("second.tar.gz", Collections.emptyMap()));

		assertThatThrownBy(() -> provider.getDirectory(version)).isInstanceOf(IOException.class)
			.hasMessageStartingWith("Unable to provide Cassandra Directory for a version: '4.0.1'")
			.hasMessageContaining(uri("first.tar.gz").toString())
			.hasMessageContaining(uri("second.tar.gz").toString());
		assertThat(client.getRequests()).containsExactly(uri("first.tar.gz"), uri("second.tar.gz"));
	}

	@Test
	void downloadWithoutContentLength(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", createCassandraArchive(version));
		client.withoutContentLength();
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		assertDirectory(provider.getDirectory(version));
		assertThat(this.out.toString()).contains("Downloading").doesNotContain("%");
	}

	@Test
	void verifyChecksumWithFileName(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		byte[] archive = createCassandraArchive(version);
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", archive);
		client.add("archive.tar.gz.sha256", (sha256(archive, root) + "  " + "archive.tar.gz").getBytes());
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.singletonMap("SHA-256", uri("archive.tar.gz.sha256"))));

		assertDirectory(provider.getDirectory(version));
		assertThat(this.out.toString()).contains("Checksums are identical");
	}

	@Test
	void failWhenChecksumFileNameDoesNotMatch(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		byte[] archive = createCassandraArchive(version);
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", archive);
		client.add("archive.tar.gz.sha256", (sha256(archive, root) + "  " + "other.tar.gz").getBytes());
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.singletonMap("SHA-256", uri("archive.tar.gz.sha256"))));

		assertThatThrownBy(() -> provider.getDirectory(version)).hasStackTraceContaining("Checksum mismatch");
	}

	@Test
	void doNotMarkDirectoryAsInitializedWhenInterrupted(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		FakeHttpClient client = new FakeHttpClient();
		client.add("archive.tar.gz", createCassandraArchive(version));
		WebCassandraDirectoryProvider provider = new FakeDirectoryProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap())) {

			@Override
			protected void extract(Path archiveFile, Path destination) throws IOException {
				super.extract(archiveFile, destination);
				Thread.currentThread().interrupt();
			}

		};
		try {
			assertDirectory(provider.getDirectory(version));
		}
		finally {
			assertThat(Thread.interrupted()).isTrue();
		}
		assertThat(root.resolve(".embedded-cassandra").resolve("4.0.1").resolve(".success")).doesNotExist();
	}

	@Test
	void extractRejectsEntriesOutsideDestination(@TempDir Path root) throws Exception {
		Path archive = root.resolve("archive.tar.gz");
		Files.write(archive, createArchive("../evil.txt"));
		Path destination = Files.createDirectories(root.resolve("destination")).toAbsolutePath();

		assertThatThrownBy(() -> this.directoryProvider.extract(archive, destination)).isInstanceOf(IOException.class)
			.hasMessage("Bad zip entry [../evil.txt]");
		assertThat(root.resolve("evil.txt")).doesNotExist();
	}

	@Test
	void extractCreatesMissingParentDirectories(@TempDir Path root) throws Exception {
		Path archive = root.resolve("archive.tar.gz");
		Files.write(archive, createArchive("a/b/c.txt"));
		Path destination = Files.createDirectories(root.resolve("destination")).toAbsolutePath();

		this.directoryProvider.extract(archive, destination);

		assertThat(destination.resolve("a/b/c.txt")).hasContent("a/b/c.txt");
	}

	private static void assertDirectory(Path directory) {
		assertThat(directory.resolve("bin")).exists();
		assertThat(directory.resolve("lib")).exists();
		assertThat(directory.resolve("conf")).exists();
	}

	private static URI getBaseUri() {
		InetSocketAddress address = httpServer.getAddress();
		if (address.getAddress() instanceof Inet6Address) {
			return URI.create(String.format("http://[%s]:%d", address.getHostName(), address.getPort()));
		}
		return URI.create(String.format("http://%s:%d", address.getHostName(), address.getPort()));
	}

	private static URI uri(String name) {
		return URI.create("http://localhost/" + name);
	}

	private static CassandraPackage packageOf(String name, Map<String, URI> checksums) {
		return new CassandraPackage(name, uri(name), checksums);
	}

	private static List<String> list(Path directory) throws IOException {
		try (Stream<Path> stream = Files.list(directory)) {
			return stream.map(path -> path.getFileName().toString()).collect(Collectors.toList());
		}
	}

	private static String sha256(byte[] content, Path directory) throws Exception {
		Path file = Files.write(directory.resolve("checksum.tmp"), content);
		try {
			return FileUtils.checksum(file, "SHA-256");
		}
		finally {
			Files.delete(file);
		}
	}

	private static byte[] createCassandraArchive(Version version) throws IOException {
		String home = "apache-cassandra-" + version + "/";
		return createArchive(home + "bin/", home + "lib/", home + "conf/", home + "conf/cassandra.yaml");
	}

	/**
	 * Creates a tar.gz archive; names ending with '/' are directories, all other entries
	 * are files whose content is their name.
	 */
	private static byte[] createArchive(String... names) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new GzipCompressorOutputStream(bytes))) {
			for (String name : names) {
				TarArchiveEntry entry = new TarArchiveEntry(name, true);
				byte[] content = name.endsWith("/") ? new byte[0] : name.getBytes(StandardCharsets.UTF_8);
				entry.setSize(content.length);
				tar.putArchiveEntry(entry);
				tar.write(content);
				tar.closeArchiveEntry();
			}
		}
		return bytes.toByteArray();
	}

	/**
	 * A {@link WebCassandraDirectoryProvider} that downloads the given packages.
	 */
	private static class FakeDirectoryProvider extends WebCassandraDirectoryProvider {

		private final List<CassandraPackage> packages;

		FakeDirectoryProvider(HttpClient httpClient, Path downloadDirectory, CassandraPackage... packages) {
			super(httpClient, downloadDirectory);
			this.packages = List.of(packages);
		}

		@Override
		protected List<CassandraPackage> getCassandraPackages(Version version) {
			return this.packages;
		}

	}

	/**
	 * An in-memory {@link HttpClient} that serves registered files and answers 404
	 * otherwise.
	 */
	private static final class FakeHttpClient implements HttpClient {

		private final Map<URI, byte[]> files = new LinkedHashMap<>();

		private final List<URI> requests = Collections.synchronizedList(new ArrayList<>());

		private boolean contentLength = true;

		void add(String name, byte[] content) {
			this.files.put(uri(name), content);
		}

		void withoutContentLength() {
			this.contentLength = false;
		}

		List<URI> getRequests() {
			return this.requests;
		}

		@Override
		public HttpResponse send(HttpRequest httpRequest, IOSupplier<? extends InputStream> bodySupplier) {
			URI uri = httpRequest.getUri();
			this.requests.add(uri);
			byte[] content = this.files.get(uri);
			HttpHeaders headers = new HttpHeaders();
			if (content != null && this.contentLength) {
				headers.add("Content-Length", String.valueOf(content.length));
			}
			return new FakeHttpResponse(uri, (content != null) ? 200 : 404, headers,
					(content != null) ? content : new byte[0]);
		}

	}

	private static final class FakeHttpResponse implements HttpResponse {

		private final URI uri;

		private final int status;

		private final HttpHeaders headers;

		private final byte[] content;

		FakeHttpResponse(URI uri, int status, HttpHeaders headers, byte[] content) {
			this.uri = uri;
			this.status = status;
			this.headers = headers;
			this.content = content;
		}

		@Override
		public URI getUri() {
			return this.uri;
		}

		@Override
		public int getStatus() {
			return this.status;
		}

		@Override
		public HttpHeaders getHeaders() {
			return this.headers;
		}

		@Override
		public InputStream getInputStream() {
			return new ByteArrayInputStream(this.content);
		}

		@Override
		public void close() {
		}

		@Override
		public String toString() {
			return "FakeHttpResponse{uri=" + this.uri + ", status=" + this.status + "}";
		}

	}

}
