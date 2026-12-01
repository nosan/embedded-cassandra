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

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link Version}.
 *
 * @author Dmytro Nosan
 */
class VersionTests {

	@Test
	void testEquals() {
		Version version = Version.parse("4.1.12");
		assertThat(version).isEqualTo(version);
		assertThat(version).isEqualTo(Version.parse("4.1.12"));
		assertThat(version).isNotEqualTo("");
	}

	@Test
	void testHashCode() {
		assertThat(Version.parse("4.1.12")).hasSameHashCodeAs("4.1.12");
	}

	@Test
	void testToString() {
		assertThat(Version.parse("5.0.0-beta2")).hasToString("5.0.0-beta2");
	}

	@Test
	void shouldParseMajorMinorPatch() {
		Version version = Version.parse("4.1.12");
		assertThat(version).isEqualTo(of(4, 1, 12));
		assertThat(version).isEqualTo(version);
		assertThat(version).isEqualByComparingTo(of(4, 1, 12));
		assertThat(version).isNotEqualByComparingTo(of(4, 2));
		assertThat(version).isNotEqualByComparingTo(of(4, 1, 2));
		assertThat(version.getMajor()).isEqualTo(4);
		assertThat(version.getMinor()).isEqualTo(1);
		assertThat(version.getPatch()).hasValue(12);
		assertThat(version.toString()).isEqualTo("4.1.12");
	}

	@Test
	void shouldParseMajorMinor() {
		Version version = Version.parse("4.1");
		assertThat(version).isEqualTo(of(4, 1));
		assertThat(version).isEqualTo(version);
		assertThat(version).isEqualByComparingTo(of(4, 1));
		assertThat(version).isNotEqualByComparingTo(of(4, 2));
		assertThat(version).isNotEqualByComparingTo(of(4, 1, 2));
		assertThat(version).isNotEqualByComparingTo(of(4, 2, 2));
		assertThat(version.getMajor()).isEqualTo(4);
		assertThat(version.getMinor()).isEqualTo(1);
		assertThat(version.getPatch()).isEmpty();
		assertThat(version.toString()).isEqualTo("4.1");
	}

	@Test
	void shouldParseBetaVersion() {
		String v = "5.1.0-beta1";
		Version version = Version.parse(v);
		assertThat(version).isEqualTo(Version.parse(v));
		assertThat(version).isEqualTo(version);
		assertThat(version).isEqualByComparingTo(Version.parse(v));
		assertThat(version).isNotEqualByComparingTo(of(5, 1, 0));
		assertThat(version).isNotEqualByComparingTo(of(5, 1, 1));
		assertThat(version).isNotEqualByComparingTo(of(5, 1));
		assertThat(version).isNotEqualByComparingTo(of(5, 1, 0, "beta2"));
		assertThat(version).isNotEqualByComparingTo(of(5, 1, "beta2"));
		assertThat(version.getMajor()).isEqualTo(5);
		assertThat(version.getMinor()).isEqualTo(1);
		assertThat(version.getPatch()).hasValue(0);
		assertThat(version.getLabel()).hasValue("beta1");
		assertThat(version.toString()).isEqualTo(v);
	}

	@Test
	void shouldNotParseInvalid() {
		assertThatThrownBy(() -> Version.parse("4.")).hasStackTraceContaining("is invalid")
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void shouldNotParseNull() {
		assertThatThrownBy(() -> Version.parse(null)).hasStackTraceContaining("Version must not be null or blank")
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void shouldNotParseEmpty() {
		assertThatThrownBy(() -> Version.parse("")).hasStackTraceContaining("Version must not be null or blank")
			.isInstanceOf(IllegalArgumentException.class);
	}

	private static Version of(int major, int minor, int patch, String label) {
		return Version.parse(String.format("%d.%d.%d-%s", major, minor, patch, label));
	}

	private static Version of(int major, int minor, int patch) {
		return Version.parse(String.format("%d.%d.%d", major, minor, patch));
	}

	private static Version of(int major, int minor, String label) {
		return Version.parse(String.format("%d.%d-%s", major, minor, label));
	}

	private static Version of(int major, int minor) {
		return Version.parse(String.format("%d.%d", major, minor));
	}

}
