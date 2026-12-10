#!/bin/sh
# Minimal Gradle wrapper launcher. Once Gradle is available, run `./gradlew wrapper`
# to regenerate the canonical scripts shipped by Gradle.
APP_HOME=$(cd "$(dirname "$0")" && pwd -P)
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
if [ -n "$JAVA_HOME" ]; then
    JAVACMD="$JAVA_HOME/bin/java"
else
    JAVACMD="java"
fi
exec "$JAVACMD" $DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS \
    "-Dorg.gradle.appname=gradlew" -classpath "$CLASSPATH" \
    org.gradle.wrapper.GradleWrapperMain "$@"
