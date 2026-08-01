# сборщик cloudbeaver (форк dmp) из текущих локальных деревьев.
# Онлайн шаги: sources + deps. Офлайн: build + test. extract — из готового образа.

BASE_DIR       ?= $(abspath .)
ARTIFACTS      ?= $(BASE_DIR)/artifacts

# имя собранного образа
IMAGE          := dmp/cloudbeaver

# корень с локальными деревьями: cloudbeaver, dbeaver, dbeaver-common
CODE_ROOT      ?= $(abspath $(BASE_DIR)/../../../..)

# версия продукта — из CloudbeaverServer.product (26.1.3 и т.п.). Тот же номер
# носит p2-репозиторий (repo.dbeaver.net/p2/ce/<версия>) — отдельно не задаётся
CB_VERSION      := $(shell grep -oE 'version="[0-9]+\.[0-9]+\.[0-9]+' $(CODE_ROOT)/cloudbeaver/server/product/web-server/CloudbeaverServer.product | head -1 | grep -oE '[0-9.]+')

# yarn 4 (berry) в webapp не вендорен (в package.json только packageManager),
# corepack качал бы его из registry — качаем cjs заранее
YARN_URL       ?= https://repo.yarnpkg.com
YARN_VERSION   ?= 4.14.1

# папка с зависимостями (make deps): m2/ (с p2-кэшем tycho) и yarn/cache/
DEPS_DIR       ?= $(ARTIFACTS)/deps/$(CB_VERSION)

# дополнительные аргументы maven (попадут в MAVEN_COMMON_OPTS)
MAVEN_ARGS     ?=

# сбросить ли кэш сборки: docker build --no-cache
NO_CACHE       ?= 0
NO_CACHE_OPT   := $(if $(filter 1,$(NO_CACHE)),--no-cache,)

# --progress есть только у buildkit; на старом docker флага нет — не подставляем
PROGRESS       ?= $(shell docker build --help 2>/dev/null | grep -q -- '--progress' && echo '--progress plain')

# портативный релиз (make extract) собирается из готового образа
RELEASE_IMAGE  ?=
RELEASE_TAG     = $(lastword $(subst :, ,$(RELEASE_IMAGE)))
RELEASE_NAME    = cloudbeaver-$(RELEASE_TAG)
OUT            ?= $(ARTIFACTS)/build/$(RELEASE_NAME)

# порт smoke-теста на хосте (в контейнере всегда 8978)
TEST_PORT      ?= 18978

# образы тулчейна (см. общую систему сборки astra-linux-based)
RUNTIME_IMAGE  ?= dmp/glibc:2.28
JAVA_IMAGE     ?= dmp/java:21-dist
NODE_IMAGE     ?= dmp/nodejs:22.22.1-dist
GCC_IMAGE      ?= dmp/gcc:14.2.0-dist

# общие build-arg: образы тулчейна и версии исходников
DOCKER_ARGS    = --build-arg RUNTIME_IMAGE=$(RUNTIME_IMAGE) \
                 --build-arg JAVA_IMAGE=$(JAVA_IMAGE) \
                 --build-arg NODE_IMAGE=$(NODE_IMAGE) \
                 --build-arg GCC_IMAGE=$(GCC_IMAGE) \
                 --build-arg CB_VERSION=$(CB_VERSION) \
                 --build-arg YARN_VERSION=$(YARN_VERSION) \
                 --build-arg EXTRA_MAVEN_ARGS="$(MAVEN_ARGS)"

.ONESHELL:
SHELL        := /bin/bash
.SHELLFLAGS  := -eu -o pipefail -c


.PHONY: help
help:
	@echo "Сборка cloudbeaver $(CB_VERSION) из текущих деревьев $(CODE_ROOT)"
	@echo "  {cloudbeaver,dbeaver,dbeaver-common} -> $(IMAGE):$(CB_VERSION)"
	@echo ""
	@echo "  make deps        выкачать зависимости -> $(DEPS_DIR)"
	@echo "                   ЕДИНСТВЕННЫЙ шаг, которому нужна сеть"
	@echo "  make all         sources + build + test (уже без сети)"
	@echo ""
	@echo "  по отдельности:"
	@echo "  make sources     подготовить исходники в artifacts/src"
	@echo "  make build       собрать образ $(IMAGE):$(CB_VERSION)"
	@echo "  make test        поднять образ и опросить GraphQL (порт $(TEST_PORT))"
	@echo "  make extract     портативная папка (продукт + java) из готового образа:"
	@echo "                   RELEASE_IMAGE=$(IMAGE):$(CB_VERSION), OUT=<куда собрать>"
	@echo "  make clean       удалить исходники и зависимости"
	@echo ""
	@echo "  Nexus для deps: положить conf/maven-settings.xml и conf/yarnrc.yml"
	@echo "  (примеры рядом), берутся как есть. BuildKit не требуется."
	@echo ""
	@echo "  Пересборка с нуля: NO_CACHE=1 make build"


.PHONY: debug
debug:
	$(info BASE_DIR       = $(BASE_DIR))
	$(info ARTIFACTS      = $(ARTIFACTS))
	$(info CODE_ROOT      = $(CODE_ROOT))
	$(info IMAGE          = $(IMAGE):$(CB_VERSION))
	$(info CB_VERSION     = $(CB_VERSION))
	$(info YARN_VERSION   = $(YARN_VERSION))
	$(info DEPS_DIR       = $(DEPS_DIR))
	$(info OUT            = $(OUT))
	$(info RELEASE_IMAGE  = $(RELEASE_IMAGE))
	$(info TEST_PORT      = $(TEST_PORT))
	$(info NO_CACHE       = $(NO_CACHE))
	@true


.PHONY: sources
sources:
	@mkdir -p $(ARTIFACTS)/src
	echo "== tar из $(CODE_ROOT) (git ls-files) =="
	for r in cloudbeaver dbeaver dbeaver-common; do
	    git -C $(CODE_ROOT)/$$r ls-files -co --exclude-standard -z              \
	        | tar -c -C $(CODE_ROOT)/$$r --null -T - --ignore-failed-read      	\
	              --transform "s,^,$$r/," --sort=name --mtime='UTC 2020-01-01' 	\
	        | gzip -n > "$(ARTIFACTS)/src/$$r-$(CB_VERSION).tar.gz"
	done
	[ -f "$(ARTIFACTS)/src/yarn-$(YARN_VERSION).cjs" ]                          \
	    || curl -fL -o "$(ARTIFACTS)/src/yarn-$(YARN_VERSION).cjs"              \
	           "$(YARN_URL)/$(YARN_VERSION)/packages/yarnpkg-cli/bin/yarn.js"
	ls -lh $(ARTIFACTS)/src/


.PHONY: deps
deps: sources
	@docker build -f $(BASE_DIR)/Dockerfile $(NO_CACHE_OPT)            \
	    $(DOCKER_ARGS)                                                 \
	    --target deps                                                  \
	    --tag $(IMAGE):$(CB_VERSION)-deps                              \
	    --progress plain                                               \
	    $(BASE_DIR)
	rm -rf $(DEPS_DIR)
	mkdir -p $(DEPS_DIR)
	cid=$$(docker create --entrypoint /bin/sh $(IMAGE):$(CB_VERSION)-deps)
	docker cp $$cid:/deps/. $(DEPS_DIR)/
	docker rm $$cid >/dev/null
	du -sh $(DEPS_DIR)/m2 $(DEPS_DIR)/yarn/cache 2>/dev/null


.PHONY: build
build: sources
	@[ -d $(DEPS_DIR)/m2 ] || { echo "нет $(DEPS_DIR)/m2 — сначала make deps"; exit 1; }
	docker build -f $(BASE_DIR)/Dockerfile $(NO_CACHE_OPT)            \
	    --target runtime                                              \
	    --build-arg MAVEN_ARGS="-o -Dmaven.repo.local=/deps/m2"       \
	    $(DOCKER_ARGS)                                                \
	    --tag $(IMAGE):$(CB_VERSION)                                  \
	    --progress plain                                              \
	    $(BASE_DIR)


.PHONY: test
test: build
	@name="cb-test"
	trap 'docker rm -f $$name >/dev/null 2>&1 || true' EXIT
	docker rm -f $$name >/dev/null 2>&1 || true
	docker run -d --name $$name -p 127.0.0.1:$(TEST_PORT):8978 $(IMAGE):$(CB_VERSION) >/dev/null
	echo "== ждем server (первый старт инициализирует workspace) =="
	for i in $$(seq 1 90); do
	    curl -fsS -o /dev/null http://127.0.0.1:$(TEST_PORT)/ 2>/dev/null && break || true
	    sleep 2
	done
	echo "== index.html с бандлом =="
	curl -fsS http://127.0.0.1:$(TEST_PORT)/ | grep -qi '<script' && echo "  ok"
	echo "== GraphQL serverConfig =="
	curl -fsS -X POST http://127.0.0.1:$(TEST_PORT)/api/gql \
	    -H 'Content-Type: application/json' \
	    -d '{"query":"query { serverConfig { name version } }"}'
	echo


.PHONY: extract
extract:
	@[ -n "$(RELEASE_IMAGE)" ] || {                                                         \
	    echo "укажи образ: make extract RELEASE_IMAGE=$(IMAGE):$(CB_VERSION)" >&2;          \
	    exit 1;                                                                             \
	}
	docker image inspect $(RELEASE_IMAGE) >/dev/null 2>&1 || {                              \
	    echo "нет образа $(RELEASE_IMAGE) — собери его (make build)" >&2;                   \
	    exit 1;                                                                             \
	}
	rm -rf "$(OUT)"
	mkdir -p "$(OUT)"
	cid=$$(docker create --entrypoint /bin/sh $(RELEASE_IMAGE))
	docker cp "$$cid:/app/cloudbeaver/$(RELEASE_TAG)/." "$(OUT)/"
	docker rm $$cid >/dev/null
	export APP_PATH="/app/cloudbeaver/$(RELEASE_TAG)" RELEASE_NAME="$(RELEASE_NAME)" IMAGE="$(RELEASE_IMAGE)"
	envsubst '$${APP_PATH}:$${RELEASE_NAME}:$${IMAGE}' < "$(BASE_DIR)/conf/cloudbeaver.service" > "$(OUT)/cloudbeaver.service"
	[ -f "$(BASE_DIR)/conf/README.md" ] && envsubst '$${APP_PATH}:$${RELEASE_NAME}:$${IMAGE}' < "$(BASE_DIR)/conf/README.md" > "$(OUT)/README.md" || true
	echo ">>> : $(OUT)"

.PHONY: clean
clean:
	rm -rf $(ARTIFACTS)/src $(DEPS_DIR)


.PHONY: all
all: sources build test
