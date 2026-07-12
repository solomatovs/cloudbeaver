#!/bin/bash
# Fast iteration for the kerberos bundle ONLY — no full image rebuild.
#
# Compiles src/ of io.cloudbeaver.service.kerberos.auth against the already-built
# platform jars INSIDE the running `dbeaver` container (its JDK 21 + /opt/cloudbeaver
# plugins as classpath), repackages the bundle jar in place, and restarts the container.
# ~15s vs ~2-3 min for `./build.sh`.
#
# Use this while iterating on kerberos Java code. It does NOT pick up changes to
# plugin.xml/MANIFEST wiring reliably (OSGi metadata is baked at image build) — for those,
# or before declaring a phase done, run the authoritative ./build.sh.
#
# Usage:
#   ./fast-rebuild.sh              # compile, swap, restart, wait for :8978
#   ./fast-rebuild.sh --no-restart # just swap the jar (restart yourself)
set -Eeuo pipefail

CONTAINER="${CONTAINER:-dbeaver}"
BUNDLE="io.cloudbeaver.service.kerberos.auth"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CB_ROOT="$(cd "$HERE/../../.." && pwd)"
SRC_DIR="$CB_ROOT/server/bundles/$BUNDLE"

RESTART=1
[ "${1:-}" = "--no-restart" ] && RESTART=0

echo "==> Copying sources into $CONTAINER"
docker exec "$CONTAINER" rm -rf /tmp/kb-build
docker exec "$CONTAINER" mkdir -p /tmp/kb-build/src /tmp/kb-build/out
docker cp "$SRC_DIR/src/." "$CONTAINER:/tmp/kb-build/src/"
docker cp "$SRC_DIR/META-INF" "$CONTAINER:/tmp/kb-build/META-INF"
docker cp "$SRC_DIR/OSGI-INF" "$CONTAINER:/tmp/kb-build/OSGI-INF"
docker cp "$SRC_DIR/icons" "$CONTAINER:/tmp/kb-build/icons"
docker cp "$SRC_DIR/plugin.xml" "$CONTAINER:/tmp/kb-build/plugin.xml"

echo "==> Compiling in-container against the platform classpath"
docker exec "$CONTAINER" bash -c '
  set -e
  cd /tmp/kb-build
  CP=$(printf "%s:" /opt/cloudbeaver/server/plugins/*.jar)
  find src -name "*.java" > sources.txt
  javac -encoding UTF-8 -source 21 -target 21 \
    --add-exports jdk.security.jgss/com.sun.security.jgss=ALL-UNNAMED \
    -cp "$CP" -d out @sources.txt
  echo "   compiled $(find out -name "*.class" | wc -l) classes"
'

echo "==> Repackaging the bundle jar in place"
docker exec "$CONTAINER" bash -c '
  set -e
  JAR=$(ls /opt/cloudbeaver/server/plugins/'"$BUNDLE"'_*.jar)
  cd /tmp/kb-build
  # refresh compiled classes and resources inside the existing jar (keeps OSGi metadata)
  cp -r META-INF OSGI-INF icons plugin.xml out/
  cd out
  jar uf "$JAR" $(find . -type f | sed "s#^\./##")
  echo "   updated $JAR"
'

if [ "$RESTART" = "1" ]; then
  echo "==> Restarting $CONTAINER"
  docker restart "$CONTAINER" >/dev/null
  for i in $(seq 1 40); do
    code=$(docker exec "$CONTAINER" curl -s -o /dev/null -w '%{http_code}' http://localhost:8978/ 2>/dev/null || echo 000)
    [ "$code" = "200" ] && break
    sleep 1
  done
  echo "   http=$code"
fi
echo "Done."
