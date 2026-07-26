BASE_DIR            ?= $(abspath .)
ARTIFACTS           ?= $(BASE_DIR)/artifacts
BUILD_CONTEXT       ?= $(BASE_DIR)
# рецепт сборки общий с тэговым сборщиком — свой Dockerfile не заводим
DOCKERFILE          ?= $(abspath $(BASE_DIR)/../cloudbeaver-dmp/Dockerfile)
# корень с локальными чекаутами: cloudbeaver, dbeaver, dbeaver-common
CODE_ROOT           ?= $(abspath $(BASE_DIR)/../../../..)

# путь, по которому дистрибутив лежит внутри -dist образа (CB_PATH в Dockerfile)
CB_PATH             ?= /opt/cloudbeaver


.DEFAULT_GOAL := help

# dev-сборка из текущих рабочих деревьев: версия одна, всегда "local".
# Тэговая сборка с GitHub — соседний проект cloudbeaver-dmp
VERSION             ?= local
# выполнять ли сброс кэша: docker build --no-cache
NO_CACHE            ?= 0

JAVA_IMAGE          ?= dmp/java:21
NODE_IMAGE          ?= dmp/nodejs:22.22.1-dist
GCC_IMAGE           ?= dmp/gcc:12.4.0-dist

# зависимости выводятся из локальных исходников сами (руками не пинить):
# p2 — из продукт-дескриптора, yarn — из packageManager в webapp/package.json
P2_DBEAVER_VERSION  ?= $(shell grep -oE 'version="[0-9]+\.[0-9]+\.[0-9]+' $(CODE_ROOT)/cloudbeaver/server/product/web-server/CloudbeaverServer.product | head -1 | grep -oE '[0-9.]+')
YARN_VERSION        ?= $(shell sed -n 's/.*"packageManager": *"yarn@\([0-9.]*\)".*/\1/p' $(CODE_ROOT)/cloudbeaver/webapp/package.json)
YARN_URL            ?= https://repo.yarnpkg.com

# дополнительные аргументы maven для backend-сборки (попадут в MAVEN_COMMON_OPTS)
MAVEN_ARGS          ?=

# базовое название для образа
IMAGE               := dmp/cloudbeaver
NO_CACHE_TEXT       := $(if $(filter 1,$(NO_CACHE)),--no-cache,)

# порт smoke-теста (отличается от cloudbeaver-dmp, чтобы не мешать друг другу)
TEST_PORT           ?= 18979


.PHONY: help
help:
	@echo "make:"
	@echo "  make all        собрать всё: sources + dist + build + test"
	@echo "  make sources    собрать тарболы из локальных чекаутов $(CODE_ROOT)"
	@echo "  make dist       собрать -dist образ $(IMAGE):$(VERSION)-dist"
	@echo "  make extract    достать дистрибутив ($(CB_PATH)) из -dist образа в $(ARTIFACTS)/build"
	@echo "  make build      собрать образ $(IMAGE):$(VERSION)"
	@echo "  make test       проверить образ: поднять server, дождаться HTTP, спросить GraphQL"
	@echo ""
	@echo "  Dev-сборка: исходники берутся из текущих рабочих деревьев"
	@echo "  $(CODE_ROOT)/{cloudbeaver,dbeaver,dbeaver-common} (git ls-files:"
	@echo "  tracked + untracked минус .gitignore). Цикл: правка кода -> make all."
	@echo "  Тарболы детерминированные (gzip -n, фикс. mtime) — если дерево не"
	@echo "  менялось, docker-кэш попадает и стадия пропускается."
	@echo "  Рецепт сборки (Dockerfile) общий с тэговым сборщиком cloudbeaver-dmp;"
	@echo "  nexus-конфиги (artifacts/maven-settings.xml, artifacts/yarnrc.yml)"
	@echo "  подкладываются сюда отдельно, artifacts не общий."
	@echo ""


.PHONY: debug
debug:
	$(info BASE_DIR       = $(BASE_DIR))
	$(info ARTIFACTS      = $(ARTIFACTS))
	$(info BUILD_CONTEXT  = $(BUILD_CONTEXT))
	$(info DOCKERFILE     = $(DOCKERFILE))
	$(info CODE_ROOT      = $(CODE_ROOT))
	$(info CB_PATH        = $(CB_PATH))
	$(info VERSION        = $(VERSION))
	$(info NO_CACHE       = $(NO_CACHE))
	$(info NO_CACHE_TEXT  = $(NO_CACHE_TEXT))
	$(info P2_VERSION     = $(P2_DBEAVER_VERSION))
	$(info YARN_VERSION   = $(YARN_VERSION))
	$(info MAVEN_ARGS     = $(MAVEN_ARGS))
	$(info TEST_PORT      = $(TEST_PORT))
	$(info IMAGE          = $(IMAGE):$(VERSION))
	@true


# тарболы из локальных рабочих деревьев. Список файлов дает git (tracked +
# untracked, минус .gitignore) — ровно то, что отдал бы GitHub по тегу, плюс
# еще не закоммиченные файлы; сборочный мусор (webapp/common-react/*/lib и пр.)
# не попадает, иначе yarn install --immutable падает на хэшах file:-зависимостей.
# gzip -n + фиксированный mtime + sort — неизменное дерево дает побайтово тот же
# тарбол, docker-кэш не сбрасывается
.PHONY: sources
.ONESHELL:
sources:
	set -e
	mkdir -p $(ARTIFACTS)/src
	echo "== tar локальных чекаутов из $(CODE_ROOT) (git ls-files) =="
	for r in cloudbeaver dbeaver dbeaver-common; do                     \
	    git -C $(CODE_ROOT)/$$r ls-files -co --exclude-standard -z      \
	    | tar -c -C $(CODE_ROOT)/$$r --null -T - --ignore-failed-read   \
	          --transform "s,^,$$r/," --sort=name --mtime='UTC 2020-01-01' \
	    | gzip -n > "$(ARTIFACTS)/src/$$r-$(VERSION).tar.gz";           \
	done
	[ -f "$(ARTIFACTS)/src/yarn-$(YARN_VERSION).cjs" ] || curl -fL -o "$(ARTIFACTS)/src/yarn-$(YARN_VERSION).cjs" "$(YARN_URL)/$(YARN_VERSION)/packages/yarnpkg-cli/bin/yarn.js"
	ls -lh $(ARTIFACTS)/src/


# docker build --target dist - дистрибутив с скомпилированными исходниками (без установки в систему)
.PHONY: dist
.ONESHELL:
dist: sources
	set -e
	docker build -f $(DOCKERFILE) $(NO_CACHE_TEXT) --target dist    \
	    --build-arg RUNTIME_IMAGE=$(JAVA_IMAGE)                     \
	    --build-arg BUILD_IMAGE=$(JAVA_IMAGE)                       \
	    --build-arg NODE_IMAGE=$(NODE_IMAGE)                        \
	    --build-arg GCC_IMAGE=$(GCC_IMAGE)                          \
	    --build-arg CB_VERSION=$(VERSION)                           \
	    --build-arg P2_DBEAVER_VERSION=$(P2_DBEAVER_VERSION)        \
	    --build-arg YARN_VERSION=$(YARN_VERSION)                    \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --tag $(IMAGE):$(VERSION)-dist                              \
	    --progress plain $(BUILD_CONTEXT)


# извлечь скомпилированный дистрибутив (/opt/cloudbeaver) из -dist образа
.PHONY: extract
.ONESHELL:
extract: dist
	set -e
	img='$(IMAGE):$(VERSION)-dist'
	dst='$(ARTIFACTS)/build/$(VERSION)'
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
.ONESHELL:
build: dist
	set -e
	docker build -f $(DOCKERFILE) $(NO_CACHE_TEXT)                  \
	    --build-arg RUNTIME_IMAGE=$(JAVA_IMAGE)                     \
	    --build-arg BUILD_IMAGE=$(JAVA_IMAGE)                       \
	    --build-arg NODE_IMAGE=$(NODE_IMAGE)                        \
	    --build-arg GCC_IMAGE=$(GCC_IMAGE)                          \
	    --build-arg CB_VERSION=$(VERSION)                           \
	    --build-arg P2_DBEAVER_VERSION=$(P2_DBEAVER_VERSION)        \
	    --build-arg YARN_VERSION=$(YARN_VERSION)                    \
	    --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"                \
	    --tag $(IMAGE):$(VERSION)                                   \
	    --progress plain $(BUILD_CONTEXT)


# тестирование собранного образа: поднимаем server со стоковым конфигом,
# ждем HTTP и спрашиваем GraphQL (serverConfig)
.PHONY: test
.ONESHELL:
test: build
	set -e
	trap 'docker rm -f cb-test-local >/dev/null 2>&1 || true' EXIT
	docker rm -f cb-test-local >/dev/null 2>&1 || true
	docker run -d --name cb-test-local -p 127.0.0.1:$(TEST_PORT):8978 $(IMAGE):$(VERSION) >/dev/null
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
.ONESHELL:
clean:
	set -e
	rm -f "$(ARTIFACTS)/src/cloudbeaver-$(VERSION).tar.gz"          \
	      "$(ARTIFACTS)/src/dbeaver-$(VERSION).tar.gz"              \
	      "$(ARTIFACTS)/src/dbeaver-common-$(VERSION).tar.gz"


.PHONY: all
all: sources dist build test
