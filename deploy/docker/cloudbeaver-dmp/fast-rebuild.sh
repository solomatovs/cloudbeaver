#!/bin/bash
# Fast iteration for a single bundle — no full image rebuild.
#
# Compiles src/ of the bundle (default org.dmp.db.krb5) against the already-built
# platform jars INSIDE the running `dbeaver` container (its JDK 21 + /opt/cloudbeaver
# plugins as classpath), repackages the bundle jar in place, and restarts the container.
# ~15s vs ~2-3 min for `./build.sh`.
#
# Use this while iterating on bundle Java code. It does NOT pick up changes to
# plugin.xml/MANIFEST wiring reliably (OSGi metadata is baked at image build) — for those,
# or before declaring a phase done, run the authoritative ./build.sh.
#
# Usage:
#   ./fast-rebuild.sh              # compile, swap, restart, wait for :8978
#   ./fast-rebuild.sh --no-restart # just swap the jar (restart yourself)
#   BUNDLE=org.dmp.service.ai ./fast-rebuild.sh
set -Eeuo pipefail

CONTAINER="${CONTAINER:-dbeaver}"
BUNDLE="${BUNDLE:-org.dmp.db.krb5}"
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
for extra in OSGI-INF icons plugin.xml; do
  if [ -e "$SRC_DIR/$extra" ]; then
    docker cp "$SRC_DIR/$extra" "$CONTAINER:/tmp/kb-build/$extra"
  fi
done

echo "==> Compiling in-container against the platform classpath"
docker exec "$CONTAINER" bash -c '
  set -e
  cd /tmp/kb-build
  # Plain bundle jars, plus the nested libs of exploded bundles (org.dmp.bundle.kerby ships
  # the Apache Kerby jars under lib/ and would otherwise be missing from the classpath).
  CP=$(printf "%s:" /opt/cloudbeaver/server/plugins/*.jar /opt/cloudbeaver/server/plugins/*/lib/*.jar)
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
  for extra in META-INF OSGI-INF icons plugin.xml; do
    if [ -e "$extra" ]; then cp -r "$extra" out/; fi
  done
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
