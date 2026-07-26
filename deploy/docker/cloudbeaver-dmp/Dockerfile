# cloudbeaver (форк dmp)
ARG RUNTIME_IMAGE=dmp/java:21
ARG BUILD_IMAGE=dmp/java:21
ARG NODE_IMAGE=dmp/nodejs:22.22.1-dist
ARG GCC_IMAGE=dmp/gcc:12.4.0-dist

FROM ${NODE_IMAGE}      AS node
FROM ${GCC_IMAGE}       AS gcc
FROM ${BUILD_IMAGE}     AS base
FROM base AS builder

ARG CB_VERSION
ARG P2_DBEAVER_VERSION
ARG YARN_VERSION=4.14.1
ARG EXTRA_MAVEN_ARGS=
ARG CB_PATH=/opt/cloudbeaver
ARG SRC=/usr/src/dmp
ARG NODE_PATH=/opt/nodejs
ARG GCC_PATH=/opt/gcc

# node для сборки webapp; его libstdc++ новее системной — берем из того же тулчейна
COPY --from=node ${NODE_PATH}/usr/local/ /usr/local/
COPY --from=gcc ${GCC_PATH}/usr/local/lib64/libstdc++.so.6* ${GCC_PATH}/usr/local/lib64/libgcc_s.so.1* ${GCC_PATH}/usr/local/lib64/libatomic.so.1* /usr/local/lib64/
RUN printf '%s\n'                                   \
        /usr/local/lib64                            \
        /usr/local/lib                              \
        > /etc/ld.so.conf.d/cloudbeaver-local.conf  \
    && ldconfig

# patch — накатывание patches/ на исходники
RUN apt-get update                                              \
    && apt-get install -y --no-install-recommends patch         \
    && apt-get clean                                            \
    && rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*

# maven-settings.xml проектный (nexus) — поверх запеченного в dmp/java, если подложен
COPY artifacts/maven-settings.xml* /tmp/mvnconf/
RUN if [ -f /tmp/mvnconf/maven-settings.xml ]; then                             \
        cp /tmp/mvnconf/maven-settings.xml /usr/local/maven/conf/settings.xml;  \
    fi                                                                          \
    && rm -rf /tmp/mvnconf

# yarn 4 (berry): в webapp он не вендорен, corepack качал бы его из registry —
# кладем скачанный заранее cjs и обертку в /usr/local/bin (скрипты package.json
# зовут yarn по имени; сам yarn поле packageManager не проверяет — это делает
# только corepack, который здесь не используется)
COPY artifacts/src/yarn-${YARN_VERSION}.cjs /usr/local/lib/yarn/yarn.cjs
RUN printf '%s\n' '#!/bin/sh' 'exec node /usr/local/lib/yarn/yarn.cjs "$@"'     \
        > /usr/local/bin/yarn                                                   \
    && chmod +x /usr/local/bin/yarn

# исходники: cloudbeaver + dbeaver (форки, общий тег dmp-<версия>) и
# dbeaver-common (апстрим, запиненный коммит). Раскладка siblings обязательна:
# pom-ы связаны относительными путями
# (cloudbeaver/server -> ../../dbeaver -> ../dbeaver-common)
COPY artifacts/src/cloudbeaver-${CB_VERSION}.tar.gz    /tmp/src/cloudbeaver.tar.gz
COPY artifacts/src/dbeaver-${CB_VERSION}.tar.gz        /tmp/src/dbeaver.tar.gz
COPY artifacts/src/dbeaver-common-${CB_VERSION}.tar.gz /tmp/src/dbeaver-common.tar.gz
COPY patches/ /tmp/src/patches/

RUN set -eux;                                                                       \
    mkdir -p ${SRC}/cloudbeaver ${SRC}/dbeaver ${SRC}/dbeaver-common;               \
    tar -xzf /tmp/src/cloudbeaver.tar.gz    -C ${SRC}/cloudbeaver    --strip-components=1; \
    tar -xzf /tmp/src/dbeaver.tar.gz        -C ${SRC}/dbeaver        --strip-components=1; \
    tar -xzf /tmp/src/dbeaver-common.tar.gz -C ${SRC}/dbeaver-common --strip-components=1; \
    for d in cloudbeaver dbeaver dbeaver-common; do                                 \
        for p in /tmp/src/patches/$d/*.diff; do                                    \
            [ -e "$p" ] || continue;                                               \
            (cd ${SRC}/$d && patch -p1 < "$p");                                    \
        done;                                                                       \
    done;                                                                           \
    rm -rf /tmp/src

# backend: апстримовый deploy/build-backend.sh как есть — git clone внутри него
# скипается (деревья dbeaver/dbeaver-common уже разложены). Кэш maven — в
# buildkit cache mount, чтобы пересборка не тянула зависимости заново
ENV MAVEN_OPTS="-Xmx6g"
WORKDIR ${SRC}/cloudbeaver/deploy
RUN --mount=type=cache,id=cbdmp-m2,target=/root/.m2/repository                     \
    set -eux;                                                                       \
    export MAVEN_COMMON_OPTS="-Drepo.p2.dbeaver.version=${P2_DBEAVER_VERSION} ${EXTRA_MAVEN_ARGS}"; \
    bash build-backend.sh

# frontend: те же шаги, что deploy/build-frontend.sh, минус yarn test (тесты —
# забота CI, не сборки образа). artifacts/yarnrc.yml дописывается в конец
# webapp/.yarnrc.yml (nexus вместо registry.yarnpkg.com); yarn-плагины уже
# вендорены в webapp/.yarn/plugins
ENV YARN_ENABLE_GLOBAL_CACHE=true \
    YARN_GLOBAL_FOLDER=/root/.yarn-global
COPY artifacts/yarnrc.yml* /tmp/yarnrc/
RUN --mount=type=cache,id=cbdmp-yarn,target=/root/.yarn-global/cache               \
    set -eux;                                                                       \
    cd ${SRC}/cloudbeaver/webapp;                                                   \
    if [ -f /tmp/yarnrc/yarnrc.yml ]; then cat /tmp/yarnrc/yarnrc.yml >> .yarnrc.yml; fi; \
    rm -rf /tmp/yarnrc;                                                             \
    yarn install --immutable;                                                       \
    cd packages/product-default;                                                    \
    yarn run bundle;                                                                \
    mkdir -p ${SRC}/cloudbeaver/deploy/cloudbeaver/web;                             \
    cp -rp lib/* ${SRC}/cloudbeaver/deploy/cloudbeaver/web/

# дистрибутив — собранный продукт (server + conf + drivers + web + скрипты запуска)
RUN set -eux;                                                                       \
    mkdir -p "$(dirname ${CB_PATH})";                                               \
    mv ${SRC}/cloudbeaver/deploy/cloudbeaver ${CB_PATH};                            \
    du -h --max-depth=1 ${CB_PATH}


# dist: только собранный /opt/cloudbeaver без исходников и maven/yarn-кэшей
FROM base AS dist
ARG CB_PATH=/opt/cloudbeaver
COPY --from=builder ${CB_PATH} ${CB_PATH}


FROM ${RUNTIME_IMAGE} AS runtime

ARG CB_PATH=/opt/cloudbeaver
# именно ENV, не ARG: их читает launch-product.sh в рантайме (chown workspace
# перед su на пользователя dbeaver), без них воркспейс остается root:root
ENV DBEAVER_UID=8978 \
    DBEAVER_GID=8978

# fontconfig/locales — java рисует шрифты (отчеты, метаданные); curl — healthcheck
RUN apt-get update                                                          \
    && apt-get install -y --no-install-recommends fontconfig locales curl   \
    && echo "en_US.UTF-8 UTF-8" >> /etc/locale.gen                          \
    && locale-gen en_US.UTF-8                                               \
    && apt-get clean                                                        \
    && rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*
ENV LANG=en_US.UTF-8

# тот же uid/gid, что у апстримового образа cloudbeaver-ce
RUN groupadd -g ${DBEAVER_GID} dbeaver \
    && useradd -u ${DBEAVER_UID} -g ${DBEAVER_GID} -m -s /bin/bash dbeaver

COPY --from=dist ${CB_PATH} ${CB_PATH}
RUN find ${CB_PATH} -type d -exec chmod 775 {} +    \
    && chmod +x ${CB_PATH}/*.sh

EXPOSE 8978
WORKDIR ${CB_PATH}

ENTRYPOINT [ "./launch-product.sh" ]
