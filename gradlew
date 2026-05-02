#!/bin/sh
# Gradle Wrapper stub — downloads Gradle via wrapper jar

APP_BASE_DIR=$(cd "$(dirname "$0")" && pwd)
CLASSPATH="$APP_BASE_DIR/gradle/wrapper/gradle-wrapper.jar"

exec java -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
