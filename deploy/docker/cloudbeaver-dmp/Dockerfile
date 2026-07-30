# cloudbeaver (форк dmp): сборка дистрибутива, без сети.
# Итоговый образ — Dockerfile.runtime, выкачивание зависимостей — Dockerfile.deps
# (тремя файлами, т.к. классический билдер выполняет все стадии до --target)
ARG BUILD_IMAGE=dmp/java:21
ARG NODE_IMAGE=dmp/nodejs:22.22.1-dist
ARG GCC_IMAGE=dmp/gcc:12.4.0-dist

FROM ${NODE_IMAGE}      AS node
FROM ${GCC_IMAGE}       AS gcc
FROM ${BUILD_IMAGE}     AS base

# srcs: тулчейн и разложенные исходники — общая база с Dockerfile.deps
FROM base AS srcs

ARG CB_VERSION
ARG YARN_VERSION=4.14.1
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

# nexus-конфиги, если подложены: maven-settings.xml — поверх запеченного в
# dmp/java, yarnrc.yml — ниже, в webapp/.yarnrc.yml. Папка копируется целиком:
# COPY по глобу с пустым результатом валит старый билдер
COPY conf/ /tmp/conf/
RUN if [ -f /tmp/conf/maven-settings.xml ]; then                                \
        cp /tmp/conf/maven-settings.xml /usr/local/maven/conf/settings.xml;     \
    fi

# yarn 4 (berry) в webapp не вендорен, а corepack качал бы его из registry —
# кладем скачанный заранее cjs и обертку в /usr/local/bin. Скрипты package.json
# зовут yarn по имени; packageManager проверяет только corepack, а его здесь нет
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

# patch ставится только когда патчи есть: без них стадии не нужен apt, а значит
# и сеть
RUN set -eux;                                                                       \
    mkdir -p ${SRC}/cloudbeaver ${SRC}/dbeaver ${SRC}/dbeaver-common;               \
    tar -xzf /tmp/src/cloudbeaver.tar.gz    -C ${SRC}/cloudbeaver    --strip-components=1; \
    tar -xzf /tmp/src/dbeaver.tar.gz        -C ${SRC}/dbeaver        --strip-components=1; \
    tar -xzf /tmp/src/dbeaver-common.tar.gz -C ${SRC}/dbeaver-common --strip-components=1; \
    if ls /tmp/src/patches/*/*.diff >/dev/null 2>&1; then                           \
        apt-get update;                                                             \
        apt-get install -y --no-install-recommends patch;                           \
        apt-get clean;                                                              \
        rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*;                      \
    fi;                                                                             \
    for d in cloudbeaver dbeaver dbeaver-common; do                                 \
        for p in /tmp/src/patches/$d/*.diff; do                                    \
            [ -e "$p" ] || continue;                                               \
            (cd ${SRC}/$d && patch -p1 < "$p");                                    \
        done;                                                                       \
    done;                                                                           \
    rm -rf /tmp/src

# conf/yarnrc.yml дописывается в конец webapp/.yarnrc.yml (nexus вместо
# registry.yarnpkg.com); yarn-плагины уже вендорены в webapp/.yarn/plugins
RUN if [ -f /tmp/conf/yarnrc.yml ]; then                                        \
        cat /tmp/conf/yarnrc.yml >> ${SRC}/cloudbeaver/webapp/.yarnrc.yml;      \
    fi                                                                          \
    && rm -rf /tmp/conf

ENV MAVEN_OPTS="-Xmx6g" \
    YARN_ENABLE_GLOBAL_CACHE=true \
    YARN_GLOBAL_FOLDER=/root/.yarn-global

# builder: сборка из папки зависимостей (make deps). maven получает -o и
# локальный репозиторий /deps/m2 через MAVEN_ARGS — эту переменную окружения
# maven 3.9 подставляет во ВСЕ вызовы mvn, поэтому апстримовый build-backend.sh
# (его git clone скипается, деревья уже разложены) править не нужно.
# Сеть режется снаружи: docker build --network none, см. Makefile
FROM srcs AS builder
ARG SRC=/usr/src/dmp
ARG CB_VERSION
ARG CB_PATH=/opt/cloudbeaver
ARG P2_DBEAVER_VERSION
ARG EXTRA_MAVEN_ARGS=
COPY artifacts/deps/${CB_VERSION}/ /deps/
WORKDIR ${SRC}/cloudbeaver/deploy
RUN set -eux;                                                                       \
    export MAVEN_COMMON_OPTS="-Drepo.p2.dbeaver.version=${P2_DBEAVER_VERSION} ${EXTRA_MAVEN_ARGS}"; \
    export MAVEN_ARGS="-o -Dmaven.repo.local=/deps/m2";                             \
    bash build-backend.sh

# frontend: те же шаги, что deploy/build-frontend.sh, минус yarn test (тесты —
# забота CI, не сборки образа)
RUN set -eux;                                                                       \
    cd ${SRC}/cloudbeaver/webapp;                                                   \
    export YARN_GLOBAL_FOLDER=/deps/yarn YARN_ENABLE_NETWORK=0;                     \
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
