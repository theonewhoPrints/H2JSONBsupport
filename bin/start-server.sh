#!/bin/sh
# Start H2 TCP Server using only the local built h2 jar to avoid classpath conflicts
# Usage: ./start-server.sh [server options]
# e.g. ./start-server.sh -tcp -tcpPort 9092 -tcpAllowOthers

DIR=$(cd "$(dirname "$0")" && pwd)
JAR="$DIR/h2-2.3.232.jar"
if [ ! -f "$JAR" ]; then
  echo "ERROR: H2 jar not found at $JAR"
  exit 1
fi

# Run Server with only the local jar on the classpath. Do not pick up $CLASSPATH or other env vars.
java -cp "$JAR" org.h2.tools.Server "$@"
