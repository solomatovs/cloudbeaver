#!/bin/bash
# Build the fork CloudBeaver docker image from local source (both forks).
#
# Context is the parent directory that contains cloudbeaver/ and dbeaver/.
# Uses the LOCAL working trees of both forks (no git push required).
#
# The image is tagged  $REGISTRY/$IMAGE_NAME:$VERSION  where VERSION is read from
# the product descriptor (CloudbeaverServer.product) so it always matches the
# CloudBeaver version actually built. Push target defaults to Docker Hub namespace
# `solomatovs`.
#
# Usage:
#   ./build.sh                       # -> solomatovs/cloudbeaver:<product-version>  (+ :latest)
#   REGISTRY=me IMAGE_NAME=cb ./build.sh
#   VERSION=26.1.3-krb ./build.sh    # override the derived version
#   IMAGE=my/cb:dev ./build.sh       # override the full tag outright
#   ./build.sh --no-cache            # extra args are forwarded to `docker build`
set -Eeuo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"   # .../cloudbeaver/deploy/docker/cloudbeaver-fork
CLOUDBEAVER_ROOT="$(cd "$HERE/../../.." && pwd)"        # .../cloudbeaver
CODE_ROOT="$(cd "$CLOUDBEAVER_ROOT/.." && pwd)"        # parent holding both forks

if [ ! -d "$CODE_ROOT/dbeaver" ]; then
    echo "ERROR: expected the dbeaver fork at $CODE_ROOT/dbeaver (sibling of cloudbeaver)." >&2
    echo "       Clone it there, or adjust the layout." >&2
    exit 1
fi

# Derive the CloudBeaver version from the product descriptor (e.g. 26.1.3.qualifier -> 26.1.3)
PRODUCT_FILE="$CLOUDBEAVER_ROOT/server/product/web-server/CloudbeaverServer.product"
DERIVED_VERSION="$(grep -oE 'version="[0-9]+\.[0-9]+\.[0-9]+' "$PRODUCT_FILE" 2>/dev/null | head -1 | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' || true)"

REGISTRY="${REGISTRY:-solomatovs}"
IMAGE_NAME="${IMAGE_NAME:-cloudbeaver}"
VERSION="${VERSION:-${DERIVED_VERSION:-dev}}"
IMAGE="${IMAGE:-$REGISTRY/$IMAGE_NAME:$VERSION}"
LATEST="$REGISTRY/$IMAGE_NAME:latest"

echo "Context : $CODE_ROOT"
echo "Version : $VERSION"
echo "Image   : $IMAGE  (+ $LATEST)"
echo

DOCKER_BUILDKIT=1 docker build \
    -f "$HERE/Dockerfile" \
    -t "$IMAGE" \
    -t "$LATEST" \
    "$@" \
    "$CODE_ROOT"

echo
echo "Built: $IMAGE"
echo "Push : docker push $IMAGE && docker push $LATEST"
