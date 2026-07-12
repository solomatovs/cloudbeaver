# syntax=docker/dockerfile:1.7
# =============================================================================
# CloudBeaver (fork) — self-contained multi-stage build.
#
# WHY THIS FILE EXISTS, AND WHY IT LIVES HERE (in the fork):
#   * Upstream ships only a *packaging* Dockerfile (deploy/docker/cloudbeaver-ce)
#     which COPYs an ALREADY-built product. The real compile is done by the host
#     scripts deploy/build-backend.sh + deploy/build-frontend.sh (need JDK/Node).
#   * This file wraps those SAME upstream scripts inside a toolchain image so the
#     whole product builds with a single `docker build`, needing only Docker.
#
# MERGE-FRIENDLY BY DESIGN:
#   * Everything we add lives under the NEW path deploy/docker/cloudbeaver-fork/.
#   * We do NOT modify any upstream file. The backend step calls upstream's
#     build-backend.sh verbatim, so when upstream changes their build you see it
#     in THEIR file's diff on merge, and `git merge upstream/devel` stays clean.
#
# BUILD CONTEXT = the directory that holds BOTH forks side by side:
#     <root>/cloudbeaver   (this fork)
#     <root>/dbeaver       (fork; DBeaver core + our future Kerberos plugins)
#   dbeaver-common (upstream, not forked) is cloned by build-backend.sh.
#   Do not run `docker build` by hand — use ./build.sh, it sets the context.
# =============================================================================

ARG JDK_IMAGE=eclipse-temurin:21-jdk
ARG MAVEN_VERSION=3.9.9
ARG NODE_MAJOR=22

# ---------- toolchain: JDK 21 + Maven/Tycho + Node + Yarn(corepack) ----------
FROM ${JDK_IMAGE} AS toolchain
ENV DEBIAN_FRONTEND=noninteractive
ARG MAVEN_VERSION
ARG NODE_MAJOR
RUN set -eux; \
    apt-get update && apt-get install -y --no-install-recommends \
        git curl ca-certificates xz-utils; \
    curl -fsSL "https://deb.nodesource.com/setup_${NODE_MAJOR}.x" | bash -; \
    apt-get install -y --no-install-recommends nodejs; \
    curl -fsSL "https://archive.apache.org/dist/maven/maven-3/${MAVEN_VERSION}/binaries/apache-maven-${MAVEN_VERSION}-bin.tar.gz" \
        | tar -xz -C /opt; \
    ln -s "/opt/apache-maven-${MAVEN_VERSION}/bin/mvn" /usr/local/bin/mvn; \
    corepack enable; \
    git config --global --add safe.directory '*'; \
    rm -rf /var/lib/apt/lists/*

# ---------- builder: compile + assemble the product ----------
FROM toolchain AS builder
ENV MAVEN_OPTS="-Xmx6g"
# Force Yarn (berry) to use a cacheable global cache instead of the in-tree one
ENV YARN_ENABLE_GLOBAL_CACHE=true
ENV YARN_GLOBAL_FOLDER=/root/.yarn-global

WORKDIR /src
# Only these two dirs enter the context (see Dockerfile.dockerignore).
COPY dbeaver     /src/dbeaver
COPY cloudbeaver /src/cloudbeaver

WORKDIR /src/cloudbeaver/deploy
# Backend — upstream script, unmodified. Clones sibling dbeaver-common, runs the
# Tycho build headless, assembles ./cloudbeaver (+ drivers + conf).
RUN --mount=type=cache,id=cbfork-m2,target=/root/.m2 \
    bash build-backend.sh

# Frontend — same commands as upstream deploy/build-frontend.sh, minus `yarn test`
# (tests belong in CI, not in the image build). See that script for reference.
RUN --mount=type=cache,id=cbfork-yarn,target=/root/.yarn-global/cache \
    set -eux; \
    mkdir -p /src/cloudbeaver/deploy/cloudbeaver/web; \
    cd /src/cloudbeaver/webapp; \
    corepack yarn install --immutable; \
    cd packages/product-default; \
    corepack yarn run bundle; \
    cp -rp lib/* /src/cloudbeaver/deploy/cloudbeaver/web/

# ---------- runtime: package the assembled product ----------
# Mirrors upstream deploy/docker/cloudbeaver-ce/Dockerfile, but based directly on
# eclipse-temurin (upstream base-java is skipped: its `COPY java.security*` finds
# no file and fails). Same dbeaver user, fonts/locale, chmod and entrypoint.
FROM ${JDK_IMAGE} AS runtime
ENV DEBIAN_FRONTEND=noninteractive
RUN set -eux; \
    apt-get update && apt-get install -y --no-install-recommends \
        fontconfig locales tzdata; \
    echo "en_US.UTF-8 UTF-8" >> /etc/locale.gen; locale-gen en_US.UTF-8; \
    rm -rf /var/lib/apt/lists/*
ENV LANG=en_US.UTF-8

ENV DBEAVER_GID=8978
ENV DBEAVER_UID=8978
RUN groupadd -g $DBEAVER_GID dbeaver && \
    useradd -g $DBEAVER_GID -m -u $DBEAVER_UID -s /bin/bash dbeaver

COPY --from=builder /src/cloudbeaver/deploy/cloudbeaver /opt/cloudbeaver

EXPOSE 8978
WORKDIR /opt/cloudbeaver/
RUN find /opt/cloudbeaver -type d -exec chmod 775 {} \; && \
    chmod +x run-cloudbeaver-server.sh launch-product.sh

ENTRYPOINT ["./launch-product.sh"]
