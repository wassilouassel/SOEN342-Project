#!/usr/bin/env bash
set -euo pipefail

root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
version=3.50.3.0
sha256=a3f53a2aa15ae9425a9e793bbe9c8e5288febeb4b65ef5c1a4e80d4c2045cf08
jar="$root/.build/sqlite-jdbc-$version.jar"

hash() {
    if command -v sha256sum >/dev/null; then
        sha256sum "$@"
    else
        shasum -a 256 "$@"
    fi
}

verify() {
    local digest
    digest=$(hash < "$1") || return
    [[ ${digest%% *} == "$sha256" ]]
}

if ! command -v java >/dev/null || ! command -v javac >/dev/null || ! command -v jar >/dev/null; then
    printf '%s\n' 'A JDK (Java 17 or newer) is required.' >&2
    exit 1
fi

mkdir -p "$root/.build"
build=$(mktemp -d "$root/.build/run.XXXXXXXX")
trap 'rm -rf -- "$build"' EXIT
if [[ ! -f "$jar" ]] || ! verify "$jar"; then
    curl --fail --silent --show-error --location --retry 3 \
        "https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/$version/sqlite-jdbc-$version.jar" \
        --output "$build/driver.jar"
    if ! verify "$build/driver.jar"; then
        printf '%s\n' 'SQLite JDBC download failed checksum verification.' >&2
        exit 1
    fi
    mv -f -- "$build/driver.jar" "$jar"
fi

# Include paths, contents, compiler identity, and build settings in the cache key.
# The subshell preserves the caller's directory for relative CLI paths.
sources=("$root"/src/clinic/*.java)
digest=$(
    { javac -version; printf '%s\n' 'release 17 encoding UTF-8'; hash "${sources[@]}"; } | hash
)
app="$root/.build/clinic-${digest%% *}.jar"
if [[ ! -f "$app" ]]; then
    mkdir "$build/classes"
    javac --release 17 -encoding UTF-8 -d "$build/classes" "${sources[@]}"
    jar --create --file "$build/clinic.jar" -C "$build/classes" .
    # Concurrent cold starts can both compile; neither can publish a partial jar.
    mv -f -- "$build/clinic.jar" "$app"
fi
java --enable-native-access=ALL-UNNAMED "-Dclinic.schemaDir=$root/database" -cp "$app:$jar" clinic.Main "$@"
