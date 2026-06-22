#!/usr/bin/env bash
#
# Launch the interactive ACP chat client against an external ACP agent.
#
# Why this script exists: `./gradlew :samples:...:run` does NOT forward your
# terminal's stdin to the app (the Gradle daemon forks a worker for the JDK 21
# toolchain, and that fork's stdin is never your TTY, so readLine() hits EOF and
# the app exits immediately). Running the compiled main class directly with java
# keeps stdin attached to your terminal.
#
# Usage (run interactively in a terminal):
#   ./samples/run-acp-chat.sh                                   # default: qwen --acp
#   ACP_AGENT_COMMAND="gemini --experimental-acp" ./samples/run-acp-chat.sh
#
set -euo pipefail

# Resolve repo root (this script lives in samples/).
cd "$(dirname "$0")/.."

# Prefer the registered JDK 21; fall back to JAVA_HOME or `java` on PATH.
JDK21="$HOME/.gradle/jdks/jdk-21.0.11+10/Contents/Home"
if [ -x "$JDK21/bin/java" ]; then
  JAVA="$JDK21/bin/java"
elif [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA="$JAVA_HOME/bin/java"
else
  JAVA="java"
fi

# Build a one-off init script that prints the sample's runtime classpath.
INIT="$(mktemp -t acp_cp.XXXXXX.gradle)"
trap 'rm -f "$INIT"' EXIT
cat > "$INIT" <<'EOF'
gradle.projectsEvaluated {
    rootProject.tasks.register('printSampleClasspath') {
        dependsOn ':samples:kotlin-acp-client-sample:classes'
        doLast {
            def p = rootProject.project(':samples:kotlin-acp-client-sample')
            println 'SAMPLE_CLASSPATH=' + p.sourceSets.main.runtimeClasspath.asPath
        }
    }
}
EOF

echo "Resolving runtime classpath via Gradle (this also compiles if needed)..."
CP="$(./gradlew -q --init-script "$INIT" printSampleClasspath 2>/dev/null | grep '^SAMPLE_CLASSPATH=' | cut -d= -f2-)"

if [ -z "$CP" ]; then
  echo "ERROR: failed to resolve classpath." >&2
  exit 1
fi

echo "Launching interactive ACP chat  (agent: ${ACP_AGENT_COMMAND:-qwen --acp})"
echo "Type 'exit' (or Ctrl+C) to quit."
echo "------------------------------------------------------------"
# exec so the java process owns this terminal's stdin directly.
exec "$JAVA" -cp "$CP" com.agentclientprotocol.samples.GeminiClientAppKt
