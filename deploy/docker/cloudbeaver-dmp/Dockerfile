ARG RUNTIME_IMAGE=dmp/glibc:2.28
ARG JAVA_IMAGE=dmp/java:21-dist
ARG NODE_IMAGE=dmp/nodejs:22.22.1-dist
ARG GCC_IMAGE=dmp/gcc:14.2.0-dist

FROM ${JAVA_IMAGE} AS java
FROM ${NODE_IMAGE} AS node
FROM ${GCC_IMAGE}  AS gcc
FROM ${RUNTIME_IMAGE} AS toolchain

COPY --from=java    /opt/java/usr/local/java    /usr/local/java
COPY --from=java    /opt/java/usr/local/maven   /usr/local/maven
COPY --from=node    /opt/nodejs/usr/local/      /usr/local/
COPY --from=gcc     /opt/gcc/usr/local/lib64/libstdc++.so.6* \
                    /opt/gcc/usr/local/lib64/libgcc_s.so.1*  \
                    /opt/gcc/usr/local/lib64/libatomic.so.1* \
                    /usr/local/lib64/

ENV JAVA_HOME=/usr/local/java \
    PATH=/usr/local/maven/bin:/usr/local/java/bin:${PATH}

RUN printf '%s\n' /usr/local/lib64 /usr/local/lib \
        > /etc/ld.so.conf.d/cloudbeaver-local.conf && ldconfig


FROM toolchain AS deps

ARG CB_VERSION                  \
    YARN_VERSION                \
    EXTRA_MAVEN_ARGS=           \
    MAVEN_ARGS="-Dmaven.repo.local=/deps/m2"

ENV MAVEN_OPTS=-Xmx6g \
    YARN_GLOBAL_FOLDER=/deps/yarn

COPY artifacts/src/yarn-${YARN_VERSION}.cjs /usr/local/lib/yarn/yarn.cjs
COPY artifacts/src/cloudbeaver-${CB_VERSION}.tar.gz    /tmp/src/cloudbeaver.tar.gz
COPY artifacts/src/dbeaver-${CB_VERSION}.tar.gz        /tmp/src/dbeaver.tar.gz
COPY artifacts/src/dbeaver-common-${CB_VERSION}.tar.gz /tmp/src/dbeaver-common.tar.gz
COPY artifacts/deps/${CB_VERSION}/ /deps/
COPY conf/ /tmp/conf/

RUN set -eu \
    && if [ -f /tmp/conf/maven-settings.xml ]; then cp /tmp/conf/maven-settings.xml /usr/local/maven/conf/settings.xml; fi \
    && if [ -f /tmp/conf/yarnrc.yml ];         then cp /tmp/conf/yarnrc.yml         /root/.yarnrc.yml;                 fi \
    && rm -rf /tmp/conf \
    && export SRC=/usr/src/dmp                                          \
    && mkdir -p                                 \
        ${SRC}/cloudbeaver                      \
        ${SRC}/dbeaver ${SRC}/dbeaver-common    \
    && tar -xzf /tmp/src/cloudbeaver.tar.gz    -C ${SRC}/cloudbeaver    --strip-components=1 \
    && tar -xzf /tmp/src/dbeaver.tar.gz        -C ${SRC}/dbeaver        --strip-components=1 \
    && tar -xzf /tmp/src/dbeaver-common.tar.gz -C ${SRC}/dbeaver-common --strip-components=1 \
    && rm -rf /tmp/src                                          \
    && cp /usr/local/lib/yarn/yarn.cjs /usr/local/bin/yarn      \
    && chmod +x /usr/local/bin/yarn                             \
    && cd ${SRC}/cloudbeaver/deploy                             \
    && export MAVEN_ARGS="${MAVEN_ARGS}"                        \
    && export MAVEN_COMMON_OPTS="${EXTRA_MAVEN_ARGS}"           \
    && bash build-backend.sh                                    \
    && cd ${SRC}/cloudbeaver/webapp                             \
    && yarn install                                             \
    && cd ${SRC}/cloudbeaver/webapp/packages/product-default    \
    && yarn run bundle


FROM ${RUNTIME_IMAGE} AS runtime

ARG CB_VERSION \
    APP_PATH=/app/cloudbeaver/${CB_VERSION} \
    DBEAVER_UID=8978 \
    DBEAVER_GID=8978

COPY --from=deps /usr/src/dmp/cloudbeaver/deploy/cloudbeaver                          ${APP_PATH}/cloudbeaver
COPY --from=deps /usr/src/dmp/cloudbeaver/webapp/packages/product-default/lib         ${APP_PATH}/cloudbeaver/web
COPY --from=java /opt/java/usr/local/java                                             ${APP_PATH}/third/java
COPY conf/cloudbeaver.env ${APP_PATH}/etc/cloudbeaver.env.tpl

RUN set -eu             \
    && apt-get update   \
    && apt-get install -y --no-install-recommends \
        fontconfig      \
        fonts-dejavu    \
        locales         \
        curl            \
        gettext-base    \
    && apt-get clean    \
    && rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*                \
    && echo "en_US.UTF-8 UTF-8" >> /etc/locale.gen                          \
    && locale-gen en_US.UTF-8                                               \
    && groupadd -g ${DBEAVER_GID} dbeaver                                   \
    && useradd -u ${DBEAVER_UID} -g ${DBEAVER_GID} -m -s /bin/bash dbeaver  \
    && chmod +x ${APP_PATH}/cloudbeaver/*.sh                                \
    && export JAVA_HOME="${APP_PATH}/third/java"                            \
    && envsubst '${APP_PATH}:${DBEAVER_UID}:${DBEAVER_GID}:${JAVA_HOME}:${PATH}' < ${APP_PATH}/etc/cloudbeaver.env.tpl > ${APP_PATH}/etc/cloudbeaver.env \
    && rm ${APP_PATH}/etc/cloudbeaver.env.tpl                               \
    && mkdir -p ${APP_PATH}/data                                            \
    && find ${APP_PATH} -type d -exec chmod 775 {} +

EXPOSE 8978
WORKDIR ${APP_PATH}/cloudbeaver
ENTRYPOINT [ "/bin/bash", "-c", "set -o allexport; source ../etc/cloudbeaver.env; set +o allexport; exec ./launch-product.sh \"$@\"", "--" ]
