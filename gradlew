#!/bin/sh
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
WRAPPER="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
if [ ! -f "$WRAPPER" ]; then
  echo "Baixe o wrapper oficial de https://services.gradle.org/distributions/gradle-8.13-wrapper.jar para $WRAPPER" >&2
  exit 1
fi
if [ -n "$JAVA_HOME" ]; then JAVA_EXE="$JAVA_HOME/bin/java"; else JAVA_EXE=java; fi
exec "$JAVA_EXE" -Dorg.gradle.appname=gradlew -classpath "$WRAPPER" org.gradle.wrapper.GradleWrapperMain "$@"
