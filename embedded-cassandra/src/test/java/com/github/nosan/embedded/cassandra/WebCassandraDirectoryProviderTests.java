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
import java.io.PrintStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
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
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;

import com.github.nosan.embedded.cassandra.WebCassandraDirectoryProvider.CassandraPackage;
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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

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
	static void beforeAll() throws Exception {
		// the files served by the HTTP server, by file name: a minimal Cassandra
		// distribution and its checksums, in both supported formats ("<hash>" and
		// "<hash> <file name>")
		String archiveName = "apache-cassandra-4.0.1-bin.tar.gz";
		byte[] archive = createCassandraArchive(Version.parse("4.0.1"));
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put(archiveName, archive);
		files.put(archiveName + ".sha512", checksum(archive, "SHA-512").getBytes(StandardCharsets.UTF_8));
		files.put(archiveName + ".sha1",
				(checksum(archive, "SHA-1") + "  " + archiveName).getBytes(StandardCharsets.UTF_8));
		httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		httpServer.createContext("/", exchange -> {
			try {
				String path = exchange.getRequestURI().getPath();
				byte[] content = files.get(path.substring(path.lastIndexOf('/') + 1));
				if (content == null) {
					exchange.sendResponseHeaders(404, -1);
					return;
				}
				exchange.sendResponseHeaders(200, content.length);
				exchange.getResponseBody().write(content);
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
		assertThat(this.out.toString()).contains("SHA-1 checksum of 'apache-cassandra-4.0.1-bin.tar.gz' is valid");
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
		assertThat(this.out.toString()).doesNotContain("is valid");
	}

	@Test
	void downloadAndExtractWhenFirstChecksumFailsToDownload() throws IOException {
		Version version = Version.parse("4.0.1");
		Map<String, URI> checksums = new LinkedHashMap<>();
		// nothing listens on port 1, so this checksum fails with a connection error
		checksums.put("SHA-512", URI.create("http://localhost:1/apache-cassandra-4.0.1-bin.tar.gz.sha512"));
		checksums.put("SHA-1",
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha1", getBaseUri(), version)));
		doReturn(List.of(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				checksums)))
			.when(this.directoryProvider)
			.getCassandraPackages(version);

		assertDirectory(this.directoryProvider.getDirectory(version));

		assertThat(this.out.toString()).contains("SHA-1 checksum of 'apache-cassandra-4.0.1-bin.tar.gz' is valid");
	}

	@Test
	void failWhenNoChecksumCanBeDownloaded() {
		Version version = Version.parse("4.0.1");
		doReturn(List.of(packageWithMissingChecksum(version))).when(this.directoryProvider)
			.getCassandraPackages(version);

		assertThatThrownBy(() -> this.directoryProvider.getDirectory(version))
			.hasStackTraceContaining("Could not download any checksum for 'apache-cassandra-4.0.1-bin.tar.gz'")
			.hasStackTraceContaining("apache-cassandra-4.0.1-bin.tar.gz.sha256")
			.hasStackTraceContaining("checksumRequired=false");

		assertThat(this.out.toString()).contains("Verifying checksum").doesNotContain("Extracting");
	}

	@Test
	void skipChecksumVerificationWhenChecksumIsNotRequired(@TempDir Path root) throws IOException {
		Version version = Version.parse("4.0.1");
		WebCassandraDirectoryProvider provider = spy(new WebCassandraDirectoryProvider(httpClient, root, false));
		doReturn(List.of(packageWithMissingChecksum(version))).when(provider).getCassandraPackages(version);

		Path directory = provider.getDirectory(version);
		assertDirectory(directory);

		assertThat(this.out.toString()).contains("Extracting");
		assertThat(this.out.toString()).contains("Downloading");
		assertThat(this.out.toString()).contains("Verifying checksum");
		assertThat(this.out.toString()).contains("100%");
		assertThat(this.out.toString()).doesNotContain("is valid");
		assertThat(this.out.toString()).contains("Could not download any checksum for");
	}

	@Test
	void checksumMismatchFailsEvenWhenChecksumIsNotRequired(@TempDir Path root) {
		Version version = Version.parse("4.0.1");
		WebCassandraDirectoryProvider provider = spy(new WebCassandraDirectoryProvider(httpClient, root, false));
		doReturn(List.of(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				Collections.singletonMap("SHA-512", URI
					.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha1", getBaseUri(), version))))))
			.when(provider)
			.getCassandraPackages(version);

		assertThatThrownBy(() -> provider.getDirectory(version)).hasStackTraceContaining("Checksum mismatch");
	}

	@Test
	void downloadAndExtractToRelativeDirectory(@TempDir Path root) throws IOException {
		// a relative path from the current directory to the temp directory starts with
		// ".."
		Path relativeRoot = Paths.get("").toAbsolutePath().relativize(root);
		this.directoryProvider = spy(new WebCassandraDirectoryProvider(httpClient, relativeRoot));
		Version version = Version.parse("4.0.1");
		List<CassandraPackage> packages = new ArrayList<>();
		packages.add(new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				Collections.emptyMap()));
		doReturn(packages).when(this.directoryProvider).getCassandraPackages(version);

		Path directory = this.directoryProvider.getDirectory(version);

		assertDirectory(directory);
		assertThat(directory).isEqualTo(root.resolve(".embedded-cassandra")
			.resolve(version.toString())
			.resolve(String.format("apache-cassandra-%s", version)));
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
		assertThat(this.out.toString()).doesNotContain("is valid");
	}

	@Test
	void failToLock() throws IOException {
		doReturn(false).when(this.directoryProvider).tryLock(any());

		assertThatThrownBy(() -> this.directoryProvider.getDirectory(Version.parse("4.0.1")))
			.hasStackTraceContaining(" File lock could not be acquire");
	}

	@Test
	void createWithDefaults() {
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider();
		assertThat(wcdp).extracting("httpClient").isInstanceOf(JdkHttpClient.class);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.proxy", null);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.readTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.connectTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", Paths.get(System.getProperty("user.home")));
		assertThat(wcdp).hasFieldOrPropertyWithValue("checksumRequired", true);
	}

	@Test
	void createWithHttpClient() {
		JdkHttpClient httpClient = new JdkHttpClient();
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider(httpClient);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient", httpClient);
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", Paths.get(System.getProperty("user.home")));
	}

	@Test
	void createWithDownloadDirectory(@TempDir Path dir) {
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider(dir);
		assertThat(wcdp).extracting("httpClient").isInstanceOf(JdkHttpClient.class);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.proxy", null);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.readTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient.connectTimeout", Duration.ofMinutes(1));
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", dir);
		assertThat(wcdp).hasFieldOrPropertyWithValue("checksumRequired", true);
	}

	@Test
	void createWithChecksumNotRequired(@TempDir Path dir) {
		JdkHttpClient httpClient = new JdkHttpClient();
		WebCassandraDirectoryProvider wcdp = new WebCassandraDirectoryProvider(httpClient, dir, false);
		assertThat(wcdp).hasFieldOrPropertyWithValue("httpClient", httpClient);
		assertThat(wcdp).hasFieldOrPropertyWithValue("downloadDirectory", dir);
		assertThat(wcdp).hasFieldOrPropertyWithValue("checksumRequired", false);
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
		HttpClient client = mockHttpClient(file("archive.tar.gz", createCassandraArchive(version)));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		Path first = provider.getDirectory(version);
		Path second = provider.getDirectory(version);

		assertThat(second).isEqualTo(first);
		assertDirectory(second);
		verify(client).send(request("archive.tar.gz"));
		verifyNoMoreInteractions(client);
	}

	@Test
	void deleteTemporaryFilesAfterSuccessfulDownload(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		HttpClient client = mockHttpClient(file("archive.tar.gz", createCassandraArchive(version)));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		provider.getDirectory(version);

		assertThat(list(root.resolve(".embedded-cassandra").resolve("4.0.1"))).containsExactlyInAnyOrder(".lock",
				".success", "apache-cassandra-4.0.1");
	}

	@Test
	void deleteTemporaryFilesAfterFailedDownload(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		HttpClient client = mockHttpClient(file("archive.tar.gz", createArchive("README.txt")));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		assertThatThrownBy(() -> provider.getDirectory(version)).isInstanceOf(IOException.class);

		assertThat(list(root.resolve(".embedded-cassandra").resolve("4.0.1"))).containsExactly(".lock");
	}

	@Test
	void failWhenArchiveDoesNotContainCassandra(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		HttpClient client = mockHttpClient(
				file("archive.tar.gz", createArchive("apache-cassandra-4.0.1/bin/", "apache-cassandra-4.0.1/conf/")));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		assertThatThrownBy(() -> provider.getDirectory(version))
			.hasStackTraceContaining("Could not find Apache Cassandra directory");
	}

	@Test
	void reportAllFailedPackages(@TempDir Path root) throws IOException {
		Version version = Version.parse("4.0.1");
		HttpClient client = mockHttpClient();
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("first.tar.gz", Collections.emptyMap()), packageOf("second.tar.gz", Collections.emptyMap()));

		assertThatThrownBy(() -> provider.getDirectory(version)).isInstanceOf(IOException.class)
			.hasMessageStartingWith("Unable to provide Cassandra Directory for a version: '4.0.1'")
			.hasMessageContaining(uri("first.tar.gz").toString())
			.hasMessageContaining(uri("second.tar.gz").toString());
		InOrder inOrder = inOrder(client);
		inOrder.verify(client).send(request("first.tar.gz"));
		inOrder.verify(client).send(request("second.tar.gz"));
		verifyNoMoreInteractions(client);
	}

	@Test
	void downloadWithoutContentLength(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		HttpClient client = mockHttpClient(false, file("archive.tar.gz", createCassandraArchive(version)));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));

		assertDirectory(provider.getDirectory(version));
		assertThat(this.out.toString()).contains("Downloading").doesNotContain("%");
	}

	@Test
	void verifyChecksumWithFileName(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		byte[] archive = createCassandraArchive(version);
		HttpClient client = mockHttpClient(file("archive.tar.gz", archive),
				file("archive.tar.gz.sha256", (checksum(archive, "SHA-256") + "  " + "archive.tar.gz").getBytes()));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.singletonMap("SHA-256", uri("archive.tar.gz.sha256"))));

		assertDirectory(provider.getDirectory(version));
		assertThat(this.out.toString()).contains("SHA-256 checksum of 'archive.tar.gz' is valid");
	}

	@Test
	void failWhenChecksumFileNameDoesNotMatch(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		byte[] archive = createCassandraArchive(version);
		HttpClient client = mockHttpClient(file("archive.tar.gz", archive),
				file("archive.tar.gz.sha256", (checksum(archive, "SHA-256") + "  " + "other.tar.gz").getBytes()));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.singletonMap("SHA-256", uri("archive.tar.gz.sha256"))));

		assertThatThrownBy(() -> provider.getDirectory(version)).hasStackTraceContaining("Checksum mismatch");
	}

	@Test
	void doNotMarkDirectoryAsInitializedWhenInterrupted(@TempDir Path root) throws Exception {
		Version version = Version.parse("4.0.1");
		HttpClient client = mockHttpClient(file("archive.tar.gz", createCassandraArchive(version)));
		WebCassandraDirectoryProvider provider = spyProvider(client, root,
				packageOf("archive.tar.gz", Collections.emptyMap()));
		doAnswer((invocation) -> {
			invocation.callRealMethod();
			Thread.currentThread().interrupt();
			return null;
		}).when(provider).extract(any(), any());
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

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void extractKeepsExecutePermissions(@TempDir Path root) throws Exception {
		Path archive = root.resolve("archive.tar.gz");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new GzipCompressorOutputStream(bytes))) {
			putFile(tar, "bin/nodetool", 0755);
			putFile(tar, "conf/cassandra.yaml", 0644);
		}
		Files.write(archive, bytes.toByteArray());
		Path destination = Files.createDirectories(root.resolve("destination")).toAbsolutePath();

		this.directoryProvider.extract(archive, destination);

		assertThat(Files.getPosixFilePermissions(destination.resolve("bin/nodetool"))).contains(
				PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE,
				PosixFilePermission.OTHERS_EXECUTE);
		assertThat(Files.getPosixFilePermissions(destination.resolve("conf/cassandra.yaml"))).doesNotContain(
				PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE,
				PosixFilePermission.OTHERS_EXECUTE);
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void extractUsesModeOfSubclass(@TempDir Path root) throws Exception {
		Path archive = root.resolve("archive.tar.gz");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new GzipCompressorOutputStream(bytes))) {
			putFile(tar, "bin/nodetool", 0644);
		}
		Files.write(archive, bytes.toByteArray());
		Path destination = Files.createDirectories(root.resolve("destination")).toAbsolutePath();
		WebCassandraDirectoryProvider provider = new WebCassandraDirectoryProvider(httpClient, root) {

			@Override
			protected int getMode(ArchiveEntry entry) {
				return 0755;
			}

		};

		provider.extract(archive, destination);

		assertThat(Files.getPosixFilePermissions(destination.resolve("bin/nodetool"))).contains(
				PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE,
				PosixFilePermission.OTHERS_EXECUTE);
	}

	private static void putFile(TarArchiveOutputStream tar, String name, int mode) throws IOException {
		TarArchiveEntry entry = new TarArchiveEntry(name);
		byte[] content = name.getBytes(StandardCharsets.UTF_8);
		entry.setSize(content.length);
		entry.setMode(mode);
		tar.putArchiveEntry(entry);
		tar.write(content);
		tar.closeArchiveEntry();
	}

	private static CassandraPackage packageWithMissingChecksum(Version version) {
		return new CassandraPackage(String.format("apache-cassandra-%1$s-bin.tar.gz", version),
				URI.create(String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz", getBaseUri(), version)),
				Collections.singletonMap("SHA-256", URI.create(
						String.format("%1$s/%2$s/apache-cassandra-%2$s-bin.tar.gz.sha256", getBaseUri(), version))));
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

	private static String checksum(byte[] content, String algorithm) throws NoSuchAlgorithmException {
		StringBuilder hex = new StringBuilder();
		for (byte b : MessageDigest.getInstance(algorithm).digest(content)) {
			hex.append(String.format("%02x", b));
		}
		return hex.toString();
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

	private static WebCassandraDirectoryProvider spyProvider(HttpClient httpClient, Path downloadDirectory,
			CassandraPackage... packages) {
		WebCassandraDirectoryProvider provider = spy(new WebCassandraDirectoryProvider(httpClient, downloadDirectory));
		doReturn(List.of(packages)).when(provider).getCassandraPackages(any());
		return provider;
	}

	private static Map.Entry<String, byte[]> file(String name, byte[] content) {
		return Map.entry(name, content);
	}

	private static HttpRequest request(String name) {
		return argThat((request) -> request.getUri().equals(uri(name)));
	}

	@SafeVarargs
	private static HttpClient mockHttpClient(Map.Entry<String, byte[]>... files) throws IOException {
		return mockHttpClient(true, files);
	}

	/**
	 * Mocks an {@link HttpClient} that serves the given files (by their
	 * {@link #uri(String) URI}) and answers with 404 otherwise.
	 */
	@SafeVarargs
	private static HttpClient mockHttpClient(boolean contentLength, Map.Entry<String, byte[]>... files)
			throws IOException {
		Map<URI, byte[]> content = new LinkedHashMap<>();
		for (Map.Entry<String, byte[]> file : files) {
			content.put(uri(file.getKey()), file.getValue());
		}
		HttpClient httpClient = mock(HttpClient.class);
		when(httpClient.send(any(HttpRequest.class))).thenAnswer((invocation) -> {
			URI uri = invocation.getArgument(0, HttpRequest.class).getUri();
			return mockHttpResponse(uri, content.get(uri), contentLength);
		});
		return httpClient;
	}

	private static HttpResponse mockHttpResponse(URI uri, byte[] content, boolean contentLength) throws IOException {
		int status = (content != null) ? 200 : 404;
		HttpHeaders headers = new HttpHeaders();
		if (content != null && contentLength) {
			headers.add("Content-Length", String.valueOf(content.length));
		}
		HttpResponse response = mock(HttpResponse.class);
		when(response.getUri()).thenReturn(uri);
		when(response.getStatus()).thenReturn(status);
		when(response.getHeaders()).thenReturn(headers);
		when(response.getInputStream())
			.thenAnswer((invocation) -> new ByteArrayInputStream((content != null) ? content : new byte[0]));
		when(response.toString()).thenReturn("HttpResponse{uri=" + uri + ", status=" + status + "}");
		return response;
	}

}
