BASE_DIR            ?= $(abspath .)
ARTIFACTS           ?= $(BASE_DIR)/artifacts
BUILD_CONTEXT       ?= $(BASE_DIR)

# путь, по которому дистрибутив лежит внутри -dist образа (CB_PATH в Dockerfile)
CB_PATH             ?= /opt/cloudbeaver


.DEFAULT_GOAL := help

# откуда исходники:
#   tag   — тарболы форков с GitHub по тегу $(TAG_PREFIX)<версия>, цепочка версий
#   local — текущие рабочие деревья $(CODE_ROOT), одна версия local (dev-цикл
#           «правка кода -> собрать -> проверить», без пуша и тегов)
SOURCE              ?= tag

# форки на GitHub; исходники качаются по тегу $(TAG_PREFIX)<версия>, напр. dmp-26.1.3.
# все ТРИ форка тегируются ОДНИМ тегом: pom-ы связаны относительными путями
# (cloudbeaver/server -> ../../dbeaver -> ../dbeaver-common)
CB_FORK             ?= solomatovs/cloudbeaver
DBEAVER_FORK        ?= solomatovs/dbeaver
COMMON_FORK         ?= solomatovs/dbeaver-common
BASE_URL            ?= https://codeload.github.com
TAG_PREFIX          ?= dmp-
# корень с локальными чекаутами (SOURCE=local): cloudbeaver, dbeaver, dbeaver-common
CODE_ROOT           ?= $(abspath $(BASE_DIR)/../../../..)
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

# список версий, которые поддерживает сборщик
VERSION_CHAIN       ?= 26.1.3

# зависимости для сборки разных версий
# java_image:   jdk + maven (см. проект java), им собирается backend (tycho)
# node_image:   -dist с node для сборки webapp
# gcc_image:    libstdc++ для node — системная в базовом образе старее
# p2_version:   -Drepo.p2.dbeaver.version, репозиторий repo.dbeaver.net/p2/ce/<версия>
# yarn:         packageManager из webapp/package.json
# узнать значения для новой версии: make versions VERSION=<версия>
# версия            runtime_image    build_image      node_image       gcc_image        p2_version  yarn
DEPS_26.1.3         := $(JAVA_IMAGE)    $(JAVA_IMAGE)    $(NODE_IMAGE)    $(GCC_IMAGE)     26.1.3      4.14.1

ifeq ($(SOURCE),local)
# версия одна, всегда local; p2 и yarn выводятся из локальных исходников сами
VERSION_CHAIN       := local
DEPS_local          := $(JAVA_IMAGE) $(JAVA_IMAGE) $(NODE_IMAGE) $(GCC_IMAGE)   \
    $(shell grep -oE 'version="[0-9]+\.[0-9]+\.[0-9]+' $(CODE_ROOT)/cloudbeaver/server/product/web-server/CloudbeaverServer.product | head -1 | grep -oE '[0-9.]+') \
    $(shell sed -n 's/.*"packageManager": *"yarn@\([0-9.]*\)".*/\1/p' $(CODE_ROOT)/cloudbeaver/webapp/package.json)
endif

# целевая версия сборки. по умолчанию берется последняя версия
VERSION             ?= $(lastword $(VERSION_CHAIN))

# базовое название для образа
IMAGE               := dmp/cloudbeaver
FIRST_VERSION       := $(firstword $(VERSION_CHAIN))
NO_CACHE_TEXT       := $(if $(filter 1,$(NO_CACHE)),--no-cache,)
TEST_PORT           ?= 18978

# папка с зависимостями сборки (make deps), своя на каждую версию: m2/ + yarn/cache/
deps_dir             = $(ARTIFACTS)/deps/$(1)

# helper: поиск предыдущей версии в VERSION_CHAIN
prev_of = $(shell echo "$(VERSION_CHAIN)" | awk -v v='$(1)' '{for(i=1;i<=NF;i++){if($$i==v){print p;exit};p=$$i}}')


.PHONY: help
help:
	@echo "make:"
	@echo "  make deps           выкачать зависимости сборки (maven + yarn) в $(call deps_dir,$(VERSION))"
	@echo "  make all            собрать всё"
	@echo "  make sources        подготовить исходники ($(SOURCE)) вплоть до $(VERSION)"
	@echo "  make dist           собрать цепочку -dist образов одну за другой до $(VERSION)"
	@echo "  make extract        достать дистрибутив ($(CB_PATH)) из -dist образа в $(ARTIFACTS)/build/<версия>"
	@echo "  make build          собрать образ $(IMAGE)"
	@echo "  make test           проверить образ $(IMAGE): поднять server, дождаться HTTP, спросить GraphQL"
	@echo "  make versions       показать версии зависимостей, которые требуют исходники (для переноса в DEPS)"
	@echo "  make clean          удалить тарболы исходников; make deps-clean — папку зависимостей"
	@echo ""
	@echo "  Исходники (SOURCE=$(SOURCE)):"
	@echo "    SOURCE=tag    ТРИ форка ($(CB_FORK), $(DBEAVER_FORK), $(COMMON_FORK))"
	@echo "                  с одним общим тегом $(TAG_PREFIX)<версия>: pom-ы связаны относительными"
	@echo "                  путями, деревья раскладываются рядом (siblings). Цепочка: $(VERSION_CHAIN)"
	@echo "                  Зависимости задаются пословно в DEPS_<версия>. make all VERSION=<версия>"
	@echo "    SOURCE=local  текущие рабочие деревья $(CODE_ROOT)/{cloudbeaver,dbeaver,dbeaver-common}"
	@echo "                  (git ls-files: tracked + untracked минус .gitignore), версия local,"
	@echo "                  версии p2 и yarn выводятся из исходников. Цикл: правка кода -> make all"
	@echo ""
	@echo "  Сеть нужна только на make deps: он прогоняет сборку и складывает зависимости"
	@echo "  в artifacts/deps/<версия>. Сама сборка идет из этой папки с отрезанной сетью"
	@echo "  (--network=none): maven c -o и -Dmaven.repo.local, yarn с enableNetwork=0."
	@echo "  Для закрытого контура кладутся artifacts/maven-settings.xml (nexus для maven"
	@echo "  central) и artifacts/yarnrc.yml (nexus вместо npm registry)."
	@echo ""


.PHONY: debug
debug:
	$(info BASE_DIR       = $(BASE_DIR))
	$(info ARTIFACTS      = $(ARTIFACTS))
	$(info CB_PATH        = $(CB_PATH))
	$(info BUILD_CONTEXT  = $(BUILD_CONTEXT))
	$(info SOURCE         = $(SOURCE))
	$(info CODE_ROOT      = $(CODE_ROOT))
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
	$(info DEPS_DIR       = $(call deps_dir,$(VERSION)))
	$(info TEST_PORT      = $(TEST_PORT))
	$(info IMAGE          = $(IMAGE):$(VERSION))
	$(info DEPS($(VERSION)) = $(DEPS_$(VERSION)))
	@true


.PHONY: sources
sources: sources-$(VERSION)

ifeq ($(SOURCE),local)
# тарболы из локальных рабочих деревьев. Список файлов дает git (tracked +
# untracked, минус .gitignore) — ровно то, что отдал бы GitHub по тегу, плюс
# еще не закоммиченные файлы; сборочный мусор (webapp/common-react/*/lib и пр.)
# не попадает, иначе yarn install --immutable падает на хэшах file:-зависимостей.
# gzip -n + фиксированный mtime + sort — неизменное дерево дает побайтово тот же
# тарбол, docker-кэш не сбрасывается
.ONESHELL:
sources-%:
	set -e
	set -- $(DEPS_$*)
	mkdir -p $(ARTIFACTS)/src
	echo "== tar локальных чекаутов из $(CODE_ROOT) (git ls-files) =="
	for r in cloudbeaver dbeaver dbeaver-common; do                     \
	    git -C $(CODE_ROOT)/$$r ls-files -co --exclude-standard -z      \
	    | tar -c -C $(CODE_ROOT)/$$r --null -T - --ignore-failed-read   \
	          --transform "s,^,$$r/," --sort=name --mtime='UTC 2020-01-01' \
	    | gzip -n > "$(ARTIFACTS)/src/$$r-$*.tar.gz";                   \
	done
	[ -f "$(ARTIFACTS)/src/yarn-$$6.cjs" ] || curl -fL -o "$(ARTIFACTS)/src/yarn-$$6.cjs" "$(YARN_URL)/$$6/packages/yarnpkg-cli/bin/yarn.js"
	ls -lh $(ARTIFACTS)/src/
else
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
endif


# единственный шаг, которому нужна сеть: прогоняет сборку и складывает все
# зависимости (локальный репозиторий maven с p2-кэшем tycho, кэш yarn) в
# artifacts/deps/<версия>; дальше dist/build собираются из этой папки без сети
.PHONY: deps
deps: deps-$(VERSION)

.ONESHELL:
deps-%: sources-%
	set -e
	set -- $(DEPS_$*)
	dst='$(call deps_dir,$*)'
	mkdir -p "$$dst"
	docker build -f Dockerfile $(NO_CACHE_TEXT) --target deps-export \
	    --build-arg RUNTIME_IMAGE=$$1                               \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$*                                   \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg YARN_VERSION=$$6                                \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --output type=local,dest="$$dst"                            \
	    --progress plain $(BUILD_CONTEXT)
	du -sh "$$dst/m2" "$$dst/yarn/cache"


.PHONY: deps-clean
deps-clean:
	rm -rf "$(call deps_dir,$(VERSION))"


# показывает версии зависимостей, которые требуют исходники указанной версии.
# Числа отсюда переносятся руками в DEPS_<версия>
.PHONY: versions
versions: versions-$(VERSION)

.ONESHELL:
versions-%:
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
	deps='$(call deps_dir,$*)'
	[ -d "$$deps/m2" ] || { echo "нет $$deps/m2 — сначала make deps VERSION=$$current"; exit 1; }
	docker build -f Dockerfile $(NO_CACHE_TEXT) --target dist       \
	    --build-arg RUNTIME_IMAGE=$$1                               \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$$current                            \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg YARN_VERSION=$$6                                \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --build-context deps="$$deps"                               \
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
	deps='$(call deps_dir,$*)'
	docker build -f Dockerfile $(NO_CACHE_TEXT)                     \
	    --build-arg RUNTIME_IMAGE=$$1                               \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$$current                            \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg YARN_VERSION=$$6                                \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --build-context deps="$$deps"                               \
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
	name="cb-test-$$current"
	trap 'docker rm -f '"$$name"' >/dev/null 2>&1 || true' EXIT
	docker rm -f "$$name" >/dev/null 2>&1 || true
	docker run -d --name "$$name" -p 127.0.0.1:$(TEST_PORT):8978 $(IMAGE):$$current >/dev/null
	echo "== ждем server (первый старт инициализирует workspace) =="
	for i in $$(seq 1 90); do \
	    curl -fsS -o /dev/null http://127.0.0.1:$(TEST_PORT)/ 2>/dev/null && break; sleep 2; done
	echo "== index.html с бандлом =="
	curl -fsS http://127.0.0.1:$(TEST_PORT)/ | grep -qi '<script' && echo "  ok"
	echo "== GraphQL serverConfig =="
	curl -fsS -X POST http://127.0.0.1:$(TEST_PORT)/api/gql         \
	    -H 'Content-Type: application/json'                         \
	    -d '{"query":"query { serverConfig { name version } }"}'; echo


.PHONY: clean
clean: clean-$(VERSION)

.ONESHELL:
clean-%:
	@current=$(*)
	set -e
	rm -f "$(ARTIFACTS)/src/cloudbeaver-$$current.tar.gz"           \
	      "$(ARTIFACTS)/src/dbeaver-$$current.tar.gz"               \
	      "$(ARTIFACTS)/src/dbeaver-common-$$current.tar.gz"


.PHONY: all
all: sources dist build test
