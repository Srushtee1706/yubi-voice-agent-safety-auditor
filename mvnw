#!/bin/sh
#
# Maven Wrapper Startup Script
# Generated for Maven 3.9.6
# Verifies wrapper JAR SHA-256 checksum on every invocation.
# Maven distribution checksum is verified by Maven Wrapper itself via distributionSha256Sum property.

set -e

# Determine the directory of this script
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
WRAPPER_DIR="$SCRIPT_DIR/.mvn/wrapper"
WRAPPER_JAR="$WRAPPER_DIR/maven-wrapper.jar"
WRAPPER_PROPERTIES="$WRAPPER_DIR/maven-wrapper.properties"

# Read wrapper URL and checksum from properties
WRAPPER_URL=$(grep "^wrapperUrl=" "$WRAPPER_PROPERTIES" | cut -d'=' -f2-)
WRAPPER_SHA256=$(grep "^wrapperSha256Sum=" "$WRAPPER_PROPERTIES" | cut -d'=' -f2-)

if [ -z "$WRAPPER_URL" ]; then
    echo "Error: wrapperUrl not found in maven-wrapper.properties"
    exit 1
fi
if [ -z "$WRAPPER_SHA256" ]; then
    echo "Error: wrapperSha256Sum not found in maven-wrapper.properties"
    exit 1
fi

# Check if wrapper jar exists, download if not
if [ ! -f "$WRAPPER_JAR" ]; then
    echo "Downloading Maven Wrapper..."
    if command -v curl >/dev/null 2>&1; then
        curl -fsSL -o "$WRAPPER_JAR" "$WRAPPER_URL"
    elif command -v wget >/dev/null 2>&1; then
        wget -q -O "$WRAPPER_JAR" "$WRAPPER_URL"
    else
        echo "Error: curl or wget required to download Maven Wrapper"
        exit 1
    fi
fi

# Verify wrapper JAR checksum on EVERY run (not just after download)
if command -v sha256sum >/dev/null 2>&1; then
    ACTUAL_SHA256=$(sha256sum "$WRAPPER_JAR" | cut -d' ' -f1)
elif command -v shasum >/dev/null 2>&1; then
    ACTUAL_SHA256=$(shasum -a 256 "$WRAPPER_JAR" | cut -d' ' -f1)
else
    echo "Error: Cannot verify wrapper checksum (sha256sum/shasum not found)"
    exit 1
fi

if [ "$ACTUAL_SHA256" != "$WRAPPER_SHA256" ]; then
    echo "Error: Maven Wrapper JAR checksum mismatch"
    echo "Expected: $WRAPPER_SHA256"
    echo "Actual:   $ACTUAL_SHA256"
    rm -f "$WRAPPER_JAR"
    exit 1
fi

# Find Java
if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVA_EXE="$JAVA_HOME/bin/java"
elif command -v java >/dev/null 2>&1; then
    JAVA_EXE="java"
else
    echo "Error: Java not found. Set JAVA_HOME or add java to PATH."
    exit 1
fi

# Execute Maven Wrapper
# Maven Wrapper will verify distribution checksum using distributionSha256Sum property
exec "$JAVA_EXE" \
    -Dmaven.multiModuleProjectDirectory="$SCRIPT_DIR" \
    -Dmaven.home="$SCRIPT_DIR/.mvn/wrapper" \
    -classpath "$WRAPPER_JAR" \
    org.apache.maven.wrapper.MavenWrapperMain "$@"