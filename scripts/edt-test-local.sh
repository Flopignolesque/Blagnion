#!/usr/bin/env bash
# Teste la couche EDT (Kotlin pur) sur la JVM, sans SDK Android.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="${EDT_TEST_DIR:-$(mktemp -d)}"
mkdir -p "$TMP/src/main/kotlin" "$TMP/src/test/kotlin" "$TMP/src/test/resources"
rm -rf "$TMP/src/main/kotlin"/* "$TMP/src/test/kotlin"/* "$TMP/src/test/resources"/*
cp "$ROOT"/app/src/main/java/fr/scodocprime/app/edt/*.kt "$TMP/src/main/kotlin/" 2>/dev/null || true
cp "$ROOT"/app/src/test/java/fr/scodocprime/app/edt/*.kt "$TMP/src/test/kotlin/"
# Messagerie (Kotlin pur aussi)
cp "$ROOT"/app/src/main/java/fr/scodocprime/app/ui/site/SiteRules.kt "$TMP/src/main/kotlin/" 2>/dev/null || true
cp "$ROOT"/app/src/test/java/fr/scodocprime/app/ui/site/SiteRulesTest.kt "$TMP/src/test/kotlin/"
cp "$ROOT"/app/src/main/java/fr/scodocprime/app/data/CasTrust.kt "$TMP/src/main/kotlin/" 2>/dev/null || true
cp "$ROOT"/app/src/test/java/fr/scodocprime/app/data/CasTrustTest.kt "$TMP/src/test/kotlin/"
# Moyennes et simulateur (Kotlin pur + org.json)
cp "$ROOT"/app/src/main/java/fr/scodocprime/app/data/{Models,Simulation}.kt "$TMP/src/main/kotlin/"
cp "$ROOT"/app/src/test/java/fr/scodocprime/app/data/SimulationTest.kt "$TMP/src/test/kotlin/"
cp "$ROOT"/app/src/main/java/fr/scodocprime/app/mail/Mail.kt "$TMP/src/main/kotlin/"
cp "$ROOT"/app/src/test/java/fr/scodocprime/app/mail/*.kt "$TMP/src/test/kotlin/"
[ -d "$ROOT/app/src/test/resources/edt" ] && cp -r "$ROOT/app/src/test/resources/edt" "$TMP/src/test/resources/"
cat > "$TMP/settings.gradle.kts" <<'G'
rootProject.name = "edt-test"
G
cat > "$TMP/build.gradle.kts" <<'G'
plugins { kotlin("jvm") version "2.0.21" }
repositories { mavenCentral() }
dependencies {
    implementation("org.json:json:20240303")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.0.21")
    testImplementation("junit:junit:4.13.2")
}
kotlin { jvmToolchain(21) }
tasks.test { testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
G
cd "$TMP" && "${GRADLE:-gradle}" test --console=plain -q
echo "EDT tests OK"
