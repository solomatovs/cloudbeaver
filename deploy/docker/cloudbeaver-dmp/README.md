# cloudbeaver (форк dmp) — сборщик портативного релиза

Сборка форка CloudBeaver из локальных исходников в стиле общей системы сборки
astra-linux-based (`/app/docker/compose/astra-linux-based`): Makefile +
многостадийный Dockerfile, исходники и зависимости готовятся заранее в
`artifacts/` (offline-подход), тулчейн — собственные базовые образы `dmp/*`.

## Что собирается

Всегда **текущие рабочие деревья** — `git ls-files -co --exclude-standard`
(отслеживаемые + ещё не закоммиченные, минус .gitignore) из трёх соседних
каталогов:

| дерево         | откуда |
|----------------|--------|
| cloudbeaver    | `../../../../cloudbeaver`  |
| dbeaver        | `../../../../dbeaver`      |
| dbeaver-common | `../../../../dbeaver-common` |

Продукт собирается из ТРЕХ деревьев, разложенных рядом (siblings) — pom-ы
связаны относительными путями (`cloudbeaver/server -> ../../dbeaver ->
../dbeaver-common`), поэтому апстримовый `build-backend.sh` (который клонировал
бы их сам) не правится — деревья уже на месте, клон скипается.

Тарболы детерминированные (`gzip -n`, фиксированный mtime, sort) — если дерево
не менялось, docker-кэш попадает. Версия продукта выводится из
`cloudbeaver/server/product/web-server/CloudbeaverServer.product` (например
26.1.3) — она же версия образа, папки зависимостей и p2-репозитория.

## Как собирается

* **backend** — апстримовый `deploy/build-backend.sh` как есть, maven/tycho из
  образа `dmp/java:21-dist`;
* **frontend** — те же шаги, что `deploy/build-frontend.sh`, минус `yarn test`
  (тесты — забота CI, не сборки образа), node из `dmp/nodejs`-dist, yarn 4
  качается заранее отдельным cjs (в webapp он не вендорен);
* **runtime** — минимальный образ поверх `dmp/glibc:2.28`: продукт + своя java.
  В `third/` — только скомпилированный нами JDK; fontconfig, шрифты, locales и
  curl ставятся из системного пакетного менеджера (`apt-get` в стадии runtime).
  Тот же uid/gid 8978 и entrypoint, что у апстримового `cloudbeaver-ce`. Все
  переменные окружения живут в `etc/cloudbeaver.env` и подхватываются при
  старте (`set -o allexport; source; set +o allexport`).

## Использование

```bash
make help        # список целей
make deps        # выкачать зависимости сборки -> artifacts/deps/<версия>
make all         # sources + build + test
make build       # только образ dmp/cloudbeaver:<версия>
make extract     # портативная папка из готового образа
```

## Онлайн / офлайн

Сеть нужна ровно одному шагу — `make deps`. Он собирает Dockerfile до стадии
`deps` (сборка backend + frontend), а yarn и maven складывают всё в `/deps`:
`m2/` — локальный репозиторий maven вместе с p2-кэшем tycho, `yarn/cache/` —
глобальный кэш yarn. Папка забирается из образа одним пайпом
(`docker run ... tar | tar -x`) в `artifacts/deps/<версия>`.

Сама сборка (`make build`) собирает Dockerfile до стадии `runtime`. maven
получает `MAVEN_ARGS="-o -Dmaven.repo.local=/deps/m2"` (переменную окружения
maven 3.9 применяет ко **всем** вызовам `mvn`, поэтому апстримовый
`build-backend.sh` не правится): своего maven-репозитория (proxy) нет, поэтому
maven работает строго из кэша, выкачанного `make deps`, и за сеть не выходит.
Сеть при этом не режется: yarn работает через proxy-репозиторий, apt в стадии
runtime — через (proxy-)репозиторий.

Папка переносится в закрытый контур как есть: положить `artifacts/deps/<версия>`
и запускать `make all` — сеть не понадобится ни на одном шаге. Из внешнего нужны
только базовые образы `dmp/*` (их привезти `docker save`/`load` или собрать из
astra-linux-based).

## Nexus

Нужен только шагу `make deps` — дальше сборка идёт из выкачанного, без сети.
Файлы кладутся в `conf/` и используются как есть (примеры лежат рядом):

* `conf/maven-settings.xml` — подменяет settings.xml в образе сборки;
* `conf/yarnrc.yml` — становится домашним `~/.yarnrc.yml`; настройки проекта
  (`webapp/.yarnrc.yml`) при этом остаются в силе, они приоритетнее.

p2-репозитории (`repo.dbeaver.net`, eclipse) tycho качает мимо maven-mirrors: на
шаге `make deps` их хосты должны быть доступны или отзеркалены с переопределением
URL — `make deps MAVEN_ARGS='-Drepo.p2.dbeaver-ce.url=... -Declipse-repo-url=...'`.

## Запуск без docker

`make extract` собирает из готового образа портативный релиз
`artifacts/build/cloudbeaver-<версия>`: продукт, своя java, `cloudbeaver.env`,
`cloudbeaver.service` и `IMAGE.txt` (образ и его digest). Папка переносится на
сервер как есть — ни docker, ни системная java не нужны; из системы нужны
обычные пакеты (`fontconfig fonts-dejavu`, см. README внутри релиза). Служба
запускает `run-cloudbeaver-server.sh` напрямую, всё окружение (включая PATH до
встроенной java) — в `cloudbeaver.env`.

Пути в env и юните проставляются под каталог установки (шаблоны в `conf/`,
переменная `$APP_PATH`):

```bash
make extract                                   # -> artifacts/build/cloudbeaver-<версия>, пути под каталог релиза
make extract RELEASE_IMAGE=dmp/cloudbeaver:26.1.3  # взять другой образ
make extract OUT=/mnt/nfs/cloudbeaver          # собрать сразу в другое место
```

Внутри образа пути прописаны на `/app/cloudbeaver/<версия>` (ARG `APP_PATH`),
при extract переписываются envsubst'ом под каталог релиза.

## Быстрая пересборка при разработке

`fast-rebuild.sh` — точечная пересборка одного бандла внутри работающего
контейнера (секунды вместо полного `make build`), см. комментарии в скрипте.
Полная сборка через Makefile нужна для релизных образов.
