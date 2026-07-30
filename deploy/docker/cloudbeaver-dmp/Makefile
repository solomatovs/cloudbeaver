BASE_DIR            ?= $(abspath .)
ARTIFACTS           ?= $(BASE_DIR)/artifacts
BUILD_CONTEXT       ?= $(BASE_DIR)

# путь, по которому дистрибутив лежит внутри -dist образа (CB_PATH в Dockerfile)
CB_PATH             ?= /opt/cloudbeaver


.DEFAULT_GOAL := help

# tag — исходники по тегу с GitHub (релиз), local — из рабочих деревьев (dev)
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

# версии, которые поддерживает сборщик (SOURCE=tag)
TAG_VERSIONS        ?= 26.1.3
VERSION_CHAIN       ?= $(TAG_VERSIONS)

# что нужно каждой версии, пословно (значения для новой — make versions):
#   runtime_image, build_image — образы рантайма и сборки (jdk + maven)
#   node_image, gcc_image      — node для webapp и его libstdc++
#   p2_version                 — repo.dbeaver.net/p2/ce/<версия> для tycho
#   yarn                       — packageManager из webapp/package.json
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
NO_CACHE_TEXT       := $(if $(filter 1,$(NO_CACHE)),--no-cache,)
TEST_PORT           ?= 18978

# --progress есть только у buildkit; на старом docker с классическим билдером
# флага нет — тогда не подставляем
PROGRESS            ?= $(shell docker build --help 2>/dev/null | grep -q -- '--progress' && echo '--progress plain')

# папка с зависимостями сборки (make deps), своя на каждую версию: m2/ + yarn/cache/
deps_dir             = $(ARTIFACTS)/deps/$(1)

# предыдущая версия в цепочке (пусто, если текущая первая)
prev_of = $(shell echo "$(VERSION_CHAIN)" | awk -v v='$(1)' '{for(i=1;i<=NF;i++){if($$i==v){print p;exit};p=$$i}}')


.PHONY: help
help:
	@echo "Сборка cloudbeaver $(VERSION) (SOURCE=$(SOURCE)) -> $(IMAGE):$(VERSION)"
	@echo ""
	@echo "  make deps       выкачать зависимости сборки -> artifacts/deps/$(VERSION)"
	@echo "                  ЕДИНСТВЕННЫЙ шаг, которому нужна сеть"
	@echo "  make all        sources + dist + build + test (уже без сети)"
	@echo ""
	@echo "  по отдельности:"
	@echo "  make sources    подготовить исходники в artifacts/src"
	@echo "  make dist       собрать дистрибутив -> $(IMAGE):$(VERSION)-dist"
	@echo "  make build      собрать итоговый образ из -dist"
	@echo "  make test       поднять образ и опросить GraphQL (порт $(TEST_PORT))"
	@echo "  make extract    выложить дистрибутив на диск -> artifacts/build/$(VERSION)"
	@echo "  make versions   какие версии зависимостей нужны исходникам (для DEPS_<версия>)"
	@echo "  make clean      удалить тарболы исходников; deps-clean — папку зависимостей"
	@echo ""
	@echo "  Откуда исходники — переменная SOURCE (сейчас $(SOURCE)):"
	@echo "    tag    тарболы трёх форков с GitHub по тегу $(TAG_PREFIX)<версия>,"
	@echo "           версии зависимостей — из таблицы DEPS_<версия>; есть: $(TAG_VERSIONS)"
	@echo "    local  рабочие деревья $(CODE_ROOT), версия всегда local,"
	@echo "           версии зависимостей выводятся из самих исходников"
	@echo ""
	@echo "  Другая версия: make all VERSION=<версия>. Пересборка с нуля: NO_CACHE=1."
	@echo "  Nexus для закрытого контура: положить conf/maven-settings.xml и conf/yarnrc.yml"
	@echo "  (рядом лежат .example). BuildKit не требуется — собирается и старым docker."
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
	$(info CB_FORK        = $(CB_FORK))
	$(info DBEAVER_FORK   = $(DBEAVER_FORK))
	$(info COMMON_FORK    = $(COMMON_FORK))
	$(info BASE_URL       = $(BASE_URL))
	$(info TAG_PREFIX     = $(TAG_PREFIX))
	$(info NO_CACHE       = $(NO_CACHE))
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
	current=$(*)
	prev='$(call prev_of,$*)'
	# предыдущие версии цепочки готовим первыми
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


# единственный шаг с сетью: прогоняет сборку и складывает её зависимости
# (репозиторий maven вместе с p2-кэшем tycho и кэш yarn) в artifacts/deps/<версия>
.PHONY: deps
deps: deps-$(VERSION)

.ONESHELL:
deps-%: sources-%
	@current=$(*)
	set -e
	set -- $(DEPS_$*)
	srcs='$(IMAGE):'"$$current"'-srcs'
	img='$(IMAGE):'"$$current"'-deps'
	dst='$(call deps_dir,$*)'
	# стадия srcs — общая база для сборки и для выкачивания; она первая в
	# Dockerfile, поэтому --target безопасен и для классического билдера
	docker build -f Dockerfile $(NO_CACHE_TEXT) --target srcs        \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$$current                            \
	    --build-arg YARN_VERSION=$$6                                \
	    --tag $$srcs                                                \
	    $(PROGRESS) $(BUILD_CONTEXT)
	ctx=$$(mktemp -d)
	cid=
	trap 'rm -rf $$ctx; [ -z "$$cid" ] || docker rm -f $$cid >/dev/null 2>&1 || true' EXIT
	docker build -f $(BASE_DIR)/Dockerfile.deps $(NO_CACHE_TEXT)     \
	    --build-arg SRCS_IMAGE=$$srcs                               \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --tag $$img                                                 \
	    $(PROGRESS) $$ctx
	# /export из образа достаём так же, как extract — docker create + docker cp
	cid=$$(docker create $$img)
	rm -rf "$$dst"
	mkdir -p "$$dst"
	docker cp "$$cid:/export/." "$$dst/"
	du -sh "$$dst/m2" "$$dst/yarn/cache"


.PHONY: deps-clean
deps-clean:
	rm -rf "$(call deps_dir,$(VERSION))"


# версии, которые требуют исходники (переносятся руками в DEPS_<версия>)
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
	echo "  java:     $$(tar -xzOf $$src --wildcards --no-wildcards-match-slash '*/.github/workflows/backend-build.yml' 2>/dev/null | sed -n 's/.*java-version: *"\([0-9]*\)".*/\1/p' | head -1)  -> нужен образ dmp/java:<версия>"


# дистрибутив: собранный продукт в образе $(IMAGE):<версия>-dist, без сети
.PHONY: dist
dist: dist-$(VERSION)

.ONESHELL:
dist-%: sources-%
	@current=$(*)
	prev='$(call prev_of,$*)'
	# предыдущие версии цепочки собираем первыми
	[ -n "$$prev" ] && $(MAKE) dist-$$prev || true
	set -e
	set -- $(DEPS_$*)
	deps='$(call deps_dir,$*)'
	[ -d "$$deps/m2" ] || { echo "нет $$deps/m2 — сначала make deps VERSION=$$current"; exit 1; }
	docker build -f Dockerfile $(NO_CACHE_TEXT) --target dist        \
	    --network none                                              \
	    --build-arg BUILD_IMAGE=$$2                                 \
	    --build-arg NODE_IMAGE=$$3                                  \
	    --build-arg GCC_IMAGE=$$4                                   \
	    --build-arg CB_VERSION=$$current                            \
	    --build-arg P2_DBEAVER_VERSION=$$5                          \
	    --build-arg YARN_VERSION=$$6                                \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --tag $(IMAGE):$$current-dist                               \
	    $(PROGRESS) $(BUILD_CONTEXT)


# выложить дистрибутив из -dist образа на диск, в artifacts/build/<версия>
.PHONY: extract
extract: extract-$(VERSION)

.ONESHELL:
extract-%: dist-%
	@current=$(*)
	set -e
	img='$(IMAGE):'"$$current"'-dist'
	dst='$(ARTIFACTS)/build/'"$$current"
	# временный контейнер из образа (без запуска), из него копируем дерево
	cid=$$(docker create $$img)
	trap 'docker rm -f $$cid >/dev/null 2>&1 || true' EXIT
	rm -rf "$$dst"
	mkdir -p "$$dst"
	docker cp "$$cid:$(CB_PATH)/." "$$dst/"
	echo "extracted $$img:$(CB_PATH) -> $$dst"
	du -h --max-depth=1 "$$dst" || true


# итоговый образ: рантайм + дистрибутив из -dist образа
.PHONY: build
build: build-$(VERSION)

.ONESHELL:
build-%: dist-%
	@current=$(*)
	prev='$(call prev_of,$*)'
	# предыдущие версии цепочки собираем первыми
	[ -n "$$prev" ] && $(MAKE) build-$$prev || true
	set -e
	set -- $(DEPS_$*)
	# сеть здесь нужна (apt: fontconfig, locales, curl); контекст пустой —
	# файлы проекта не участвуют, дистрибутив берётся из -dist образа
	ctx=$$(mktemp -d)
	trap 'rm -rf $$ctx' EXIT
	docker build -f $(BASE_DIR)/Dockerfile.runtime $(NO_CACHE_TEXT)   \
	    --build-arg RUNTIME_IMAGE=$$1                               \
	    --build-arg DIST_IMAGE=$(IMAGE):$$current-dist              \
	    --tag $(IMAGE):$$current                                    \
	    $(PROGRESS) $$ctx


# smoke-тест: поднять server со стоковым конфигом, дождаться HTTP, спросить GraphQL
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
