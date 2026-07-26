BASE_DIR            ?= $(abspath .)
ARTIFACTS           ?= $(BASE_DIR)/artifacts
BUILD_CONTEXT       ?= $(BASE_DIR)

# путь, по которому дистрибутив лежит внутри -dist образа (CB_PATH в Dockerfile)
CB_PATH             ?= /opt/cloudbeaver


.DEFAULT_GOAL := help

# список версий, которые поддерживает сборщик
VERSION_CHAIN       ?= 26.1.3
# целевая версия сборки. по умолчанию берется последняя версия
VERSION             ?= $(lastword $(VERSION_CHAIN))
# форки на GitHub; исходники качаются по тегу $(TAG_PREFIX)<версия>, напр. dmp-26.1.3.
# все ТРИ форка тегируются ОДНИМ тегом: pom-ы связаны относительными путями
# (cloudbeaver/server -> ../../dbeaver -> ../dbeaver-common)
CB_FORK             ?= solomatovs/cloudbeaver
DBEAVER_FORK        ?= solomatovs/dbeaver
COMMON_FORK         ?= solomatovs/dbeaver-common
BASE_URL            ?= https://codeload.github.com
TAG_PREFIX          ?= dmp-
# yarn 4 (berry) в webapp НЕ вендорен (только packageManager в package.json),
# corepack качал бы его из registry — качаем cjs заранее, версия в DEPS
YARN_URL            ?= https://repo.yarnpkg.com
# выполнять ли сброс кэша: docker build --no-cache
NO_CACHE            ?= 0

# jdk 21 (см. апстримовый .github/workflows: java-version 21) + maven из проекта java
JAVA_IMAGE          ?= dmp/java:21
NODE_IMAGE          ?= dmp/nodejs:22.22.1-dist
GCC_IMAGE           ?= dmp/gcc:12.4.0-dist

# дополнительные аргументы maven для backend-сборки (попадут в MAVEN_COMMON_OPTS)
MAVEN_ARGS          ?=

# зависимости для сборки разных версий
# java_image:   jdk + maven (см. проект java), им собирается backend (tycho)
# node_image:   -dist с node для сборки webapp
# gcc_image:    libstdc++ для node — системная в базовом образе старее
# p2_version:   -Drepo.p2.dbeaver.version, репозиторий repo.dbeaver.net/p2/ce/<версия>
# yarn:         packageManager из webapp/package.json
# узнать значения для новой версии: make deps VERSION=<версия>
# версия            runtime_image    build_image      node_image       gcc_image        p2_version  yarn
DEPS_26.1.3         := $(JAVA_IMAGE)    $(JAVA_IMAGE)    $(NODE_IMAGE)    $(GCC_IMAGE)     26.1.3      4.14.1

# базовое название для образа
IMAGE               := dmp/cloudbeaver
FIRST_VERSION       := $(firstword $(VERSION_CHAIN))
NO_CACHE_TEXT       := $(if $(filter 1,$(NO_CACHE)),--no-cache,)


# helper: поиск предыдущей версии в VERSION_CHAIN
prev_of = $(shell echo "$(VERSION_CHAIN)" | awk -v v='$(1)' '{for(i=1;i<=NF;i++){if($$i==v){print p;exit};p=$$i}}')


.PHONY: help
help:
	@echo "make:"
	@echo "  make all            собрать всё"
	@echo "  make sources        скачать исходники для цепочки вплоть до $(VERSION)"
	@echo "  make deps           показать версии зависимостей, которые требуют исходники $(VERSION) (для переноса в DEPS)"
	@echo "  make dist           собрать цепочку -dist образов одну за другой до $(VERSION)"
	@echo "  make extract        достать дистрибутив ($(CB_PATH)) из -dist образа в $(ARTIFACTS)/build/<версия>"
	@echo "  make build          собрать образ $(IMAGE)"
	@echo "  make test           проверить образ $(IMAGE): поднять server, дождаться HTTP, спросить GraphQL"
	@echo ""
	@echo "  (сборка из локальных чекаутов без GitHub — соседний проект cloudbeaver-dmp-local)"
	@echo ""
	@echo "  Цепочка: $(VERSION_CHAIN)"
	@echo "  Исходники — ТРИ форка ($(CB_FORK), $(DBEAVER_FORK), $(COMMON_FORK))"
	@echo "  с одним общим тегом $(TAG_PREFIX)<версия>: pom-ы связаны относительными"
	@echo "  путями, деревья раскладываются рядом (siblings)."
	@echo "  Backend собирает апстримовый deploy/build-backend.sh (mvn/tycho из $(JAVA_IMAGE)),"
	@echo "  frontend — те же шаги, что deploy/build-frontend.sh, минус yarn test."
	@echo "  Для закрытого контура подкладываются artifacts/maven-settings.xml (nexus для"
	@echo "  maven central; p2-репозитории tycho качает напрямую — их хосты должны быть"
	@echo "  доступны или отзеркалены) и artifacts/yarnrc.yml (nexus вместо npm registry)."
	@echo "  Зависимости задаются пословно в DEPS_<версия>."
	@echo "  Другая версия: make all VERSION=<версия>"
	@echo ""


.PHONY: debug
debug:
	$(info BASE_DIR       = $(BASE_DIR))
	$(info ARTIFACTS      = $(ARTIFACTS))
	$(info CB_PATH        = $(CB_PATH))
	$(info BUILD_CONTEXT  = $(BUILD_CONTEXT))
	$(info VERSION_CHAIN  = $(VERSION_CHAIN))
	$(info VERSION        = $(VERSION))
	$(info FIRST_VERSION  = $(FIRST_VERSION))
	$(info CB_FORK        = $(CB_FORK))
	$(info DBEAVER_FORK   = $(DBEAVER_FORK))
	$(info COMMON_FORK    = $(COMMON_FORK))
	$(info BASE_URL       = $(BASE_URL))
	$(info TAG_PREFIX     = $(TAG_PREFIX))
	$(info NO_CACHE       = $(NO_CACHE))
	$(info NO_CACHE_TEXT  = $(NO_CACHE_TEXT))
	$(info MAVEN_ARGS     = $(MAVEN_ARGS))
	$(info IMAGE          = $(IMAGE):$(VERSION))
	$(info DEPS($(VERSION)) = $(DEPS_$(VERSION)))
	@true


# Скачиваем зависимости для сборки дистрибутива
.PHONY: sources
sources: sources-$(VERSION)

.ONESHELL:
sources-%:
	@current=$(*)
	@prev='$(call prev_of,$*)'
	# вызываем рекурсивно предыдущую версию
	[ -n "$$prev" ] && $(MAKE) sources-$$prev || true
	set -e
	set -- $(DEPS_$*)
	yarn=$$6
	mkdir -p $(ARTIFACTS)/src
	[ -f "$(ARTIFACTS)/src/cloudbeaver-$$current.tar.gz" ]    || curl -fL -o "$(ARTIFACTS)/src/cloudbeaver-$$current.tar.gz"    "$(BASE_URL)/$(CB_FORK)/tar.gz/refs/tags/$(TAG_PREFIX)$$current"
	[ -f "$(ARTIFACTS)/src/dbeaver-$$current.tar.gz" ]        || curl -fL -o "$(ARTIFACTS)/src/dbeaver-$$current.tar.gz"        "$(BASE_URL)/$(DBEAVER_FORK)/tar.gz/refs/tags/$(TAG_PREFIX)$$current"
	[ -f "$(ARTIFACTS)/src/dbeaver-common-$$current.tar.gz" ] || curl -fL -o "$(ARTIFACTS)/src/dbeaver-common-$$current.tar.gz" "$(BASE_URL)/$(COMMON_FORK)/tar.gz/refs/tags/$(TAG_PREFIX)$$current"
	[ -f "$(ARTIFACTS)/src/yarn-$$yarn.cjs" ]                 || curl -fL -o "$(ARTIFACTS)/src/yarn-$$yarn.cjs"                 "$(YARN_URL)/$$yarn/packages/yarnpkg-cli/bin/yarn.js"


# Показывает версии зависимостей, которые требуют исходники указанной версии.
# Числа отсюда переносятся руками в DEPS_<версия>. Работает и для версии,
# которой еще нет в DEPS — тарбол качает сам
.PHONY: deps
deps: deps-$(VERSION)

.ONESHELL:
deps-%:
	@current=$(*)
	set -e
	mkdir -p $(ARTIFACTS)/src
	src='$(ARTIFACTS)/src/cloudbeaver-'"$$current"'.tar.gz'
	[ -f "$$src" ] || curl -fsL -o "$$src" "$(BASE_URL)/$(CB_FORK)/tar.gz/refs/tags/$(TAG_PREFIX)$$current"
	echo "cloudbeaver $$current:"
	echo "  product:  $$(tar -xzOf $$src --wildcards --no-wildcards-match-slash '*/server/product/web-server/CloudbeaverServer.product' | grep -oE 'version="[0-9]+\.[0-9]+\.[0-9]+' | head -1 | grep -oE '[0-9.]+')  -> p2_version в DEPS (repo.dbeaver.net/p2/ce/<версия> должен существовать)"
	echo "  yarn:     $$(tar -xzOf $$src --wildcards --no-wildcards-match-slash '*/webapp/package.json' | sed -n 's/.*"packageManager": *"yarn@\([0-9.]*\)".*/\1/p')  -> yarn в DEPS"
	echo "  java:     $$(tar -xzOf $$src --wildcards --no-wildcards-match-slash '*/.github/workflows/push-pr-devel.yml' 2>/dev/null | sed -n 's/.*java-version: *"\([0-9]*\)".*/\1/p' | head -1)  -> нужен образ dmp/java:<версия>"


# docker build --target dist - дистрибутив с скомпилированными исходниками (без установки в систему)
.PHONY: dist
dist: dist-$(VERSION)

.ONESHELL:
dist-%: sources-%
	@current=$(*)
	prev='$(call prev_of,$*)'
	# рекурсивно собираем предыдущую версию
	[ -n "$$prev" ] && $(MAKE) dist-$$prev || true
	set -e
	set -- $(DEPS_$*)
	docker build -f Dockerfile $(NO_CACHE_TEXT) --target dist       \
	    --build-arg RUNTIME_IMAGE=$$1                               \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$$current                            \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg YARN_VERSION=$$6                                \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --tag $(IMAGE):$$current-dist                               \
	    --progress plain $(BUILD_CONTEXT)


# извлечь скомпилированный дистрибутив (/opt/cloudbeaver) из -dist образа
# в artifacts/build/<версия>
.PHONY: extract
extract: extract-$(VERSION)

.ONESHELL:
extract-%: dist-%
	@current=$(*)
	set -e
	img='$(IMAGE):'"$$current"'-dist'
	dst='$(ARTIFACTS)/build/'"$$current"
	# создаём временный контейнер из -dist образа (без запуска) и копируем из него дерево
	cid=$$(docker create $$img)
	trap 'docker rm -f $$cid >/dev/null 2>&1 || true' EXIT
	rm -rf "$$dst"
	mkdir -p "$$dst"
	docker cp "$$cid:$(CB_PATH)/." "$$dst/"
	echo "extracted $$img:$(CB_PATH) -> $$dst"
	du -h --max-depth=1 "$$dst" || true


# docker build - истоговый образ с установленным ПО (установка из дистрибутива)
.PHONY: build
build: build-$(VERSION)

.ONESHELL:
build-%: dist-%
	@current=$(*)
	prev='$(call prev_of,$*)'
	# рекурсивно собираем предыдущую версию
	[ -n "$$prev" ] && $(MAKE) build-$$prev || true
	set -e
	set -- $(DEPS_$*)
	docker build -f Dockerfile $(NO_CACHE_TEXT)                     \
	    --build-arg RUNTIME_IMAGE=$$1                               \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$$current                            \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg YARN_VERSION=$$6                                \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --tag $(IMAGE):$$current                                    \
	    --progress plain $(BUILD_CONTEXT)


# тестирование собранного образа: поднимаем server со стоковым конфигом,
# ждем HTTP и спрашиваем GraphQL (serverConfig)
.PHONY: test
test: test-$(VERSION)

.ONESHELL:
test-%: build-%
	@current=$(*)
	set -e
	trap 'docker rm -f cb-test >/dev/null 2>&1 || true' EXIT
	docker run -d --name cb-test -p 127.0.0.1:18978:8978 $(IMAGE):$$current >/dev/null
	echo "== ждем server (первый старт инициализирует workspace) =="
	for i in $$(seq 1 90); do \
	    curl -fsS -o /dev/null http://127.0.0.1:18978/ 2>/dev/null && break; sleep 2; done
	echo "== index.html с бандлом =="
	curl -fsS http://127.0.0.1:18978/ | grep -qi '<script' && echo "  ok"
	echo "== GraphQL serverConfig =="
	curl -fsS -X POST http://127.0.0.1:18978/api/gql                \
	    -H 'Content-Type: application/json'                         \
	    -d '{"query":"query { serverConfig { name version } }"}'; echo


.PHONY: clean
clean: clean-$(VERSION)

.ONESHELL:
clean-%:
	@current=$(*)
	@prev='$(call prev_of,$*)'
	# вызываем рекурсивно предыдущую версию
	[ -n "$$prev" ] && $(MAKE) clean-$$prev || true
	set -e
	rm -f "$(ARTIFACTS)/src/cloudbeaver-$$current.tar.gz"           \
	      "$(ARTIFACTS)/src/dbeaver-$$current.tar.gz"               \
	      "$(ARTIFACTS)/src/dbeaver-common-$$current.tar.gz"


.PHONY: all
all: sources dist build test
