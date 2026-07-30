# cloudbeaver (форк dmp) — сборщик docker-образа

Сборка форка CloudBeaver из исходников в стиле общей системы сборки
astra-linux-based (`/app/docker/compose/astra-linux-based`): Makefile +
многостадийный Dockerfile, исходники и зависимости качаются заранее в `artifacts/`
(offline-подход), тулчейн — собственные базовые образы `dmp/*`.

## Откуда берутся исходники

Два режима, переключаются переменной `SOURCE`:

| `SOURCE` | исходники | версия |
|----------|-----------|--------|
| `tag` (по умолчанию) | тарболы форков с GitHub по тегу `dmp-<версия>` | цепочка `VERSION_CHAIN` |
| `local` | текущие рабочие деревья `../../../../{cloudbeaver,dbeaver,dbeaver-common}` | всегда `local` |

`SOURCE=local` — для цикла «правка кода → собрать → проверить», без пуша и
тегов: список файлов даёт `git ls-files -co --exclude-standard` (то же, что
отдал бы GitHub по тегу, плюс ещё не закоммиченные файлы; игнорируемый git'ом
сборочный мусор не попадает, иначе `yarn install --immutable` падает на хэшах
file:-зависимостей). Тарболы детерминированные (`gzip -n`, фиксированный mtime,
sort) — если дерево не менялось, docker-кэш попадает. Версии p2 и yarn в этом
режиме выводятся из самих исходников, руками не задаются.

Продукт собирается из ТРЕХ деревьев, разложенных рядом (siblings) — pom-ы
связаны относительными путями (`cloudbeaver/server -> ../../dbeaver ->
../dbeaver-common`):

| дерево         | откуда                          | ревизия                     |
|----------------|---------------------------------|-----------------------------|
| cloudbeaver    | `solomatovs/cloudbeaver`        | тег `dmp-<версия>`          |
| dbeaver        | `solomatovs/dbeaver`            | тег `dmp-<версия>` (тот же) |
| dbeaver-common | `solomatovs/dbeaver-common`     | тег `dmp-<версия>` (тот же) |

Все три форка тегируются **одним** тегом `dmp-<версия>` (например `dmp-26.1.3`) —
сборщик качает три тарбола по нему. Апстримовый `build-backend.sh` клонировал бы
dbeaver и dbeaver-common с HEAD апстрима — здесь деревья раскладываются заранее
из тегов, поэтому его `git clone` скипается и ревизии воспроизводимы.

## Как собирается

* **backend** — апстримовый `deploy/build-backend.sh` как есть (его `git clone`
  скипается — деревья уже разложены), maven/tycho из образа `dmp/java:21`;
* **frontend** — те же шаги, что `deploy/build-frontend.sh`, минус `yarn test`
  (тесты — забота CI, не сборки образа), node из `dmp/nodejs`-dist, yarn 4
  качается заранее отдельным cjs (в webapp он не вендорен);
* **runtime** — дистрибутив `/opt/cloudbeaver` поверх `dmp/java:21`, тот же
  uid/gid 8978 и entrypoint, что у апстримового `cloudbeaver-ce`.

## Использование

```bash
make help                       # список целей и текущий режим
make deps                       # выкачать зависимости сборки -> artifacts/deps/<версия>
make all                        # sources + dist + build + test
make build                      # только образ dmp/cloudbeaver:<версия>
make all SOURCE=local           # то же из локальных рабочих деревьев
make versions VERSION=<версия>  # версии зависимостей из исходников (для DEPS)
```

Новая версия: добавить `<версия>` в `VERSION_CHAIN`, завести строку
`DEPS_<версия>` (подсказки — `make versions VERSION=<версия>`), протегировать все
три форка `dmp-<версия>`.

## Зависимости и сборка без сети

Сеть нужна ровно одному шагу — `make deps`. Он собирает `Dockerfile.deps` поверх
стадии `srcs`, складывает всё в `/export` и достаёт оттуда тем же способом, что
`make extract` (`docker create` + `docker cp`), в `artifacts/deps/<версия>`:
`m2/` — локальный репозиторий maven вместе с p2-кэшем tycho, `yarn/cache/` —
глобальный кэш yarn.

Сама сборка (`Dockerfile`, цель `dist`) берёт папку обычным
`COPY artifacts/deps/<версия>/` из контекста и запускается с
`docker build --network none`. maven при этом получает
`MAVEN_ARGS="-o -Dmaven.repo.local=/deps/m2"` (переменную окружения maven 3.9
применяет ко **всем** вызовам `mvn`, поэтому апстримовый `build-backend.sh` не
правится), yarn — `YARN_ENABLE_NETWORK=0`. Одного `-o` мало: tycho всё равно ходит
за `p2.index` — режет именно `--network none`, метаданные берутся из tycho-кэша в
папке. `apt-get` в сборочных стадиях не вызывается вовсе, пока в `patches/` нет
`*.diff` (только для них нужен `patch`).

Итоговый образ — отдельный `Dockerfile.runtime` поверх готового `-dist`: ему нужен
`apt-get` (fontconfig, locales, curl), поэтому он идёт с сетью и не тянет за собой
пересборку сборочных стадий (в buildkit сетевой режим входит в ключ кэша).

Три Dockerfile'а — не украшение: классический билдер (без BuildKit) выполняет
**все** стадии до `--target`, поэтому онлайновая стадия не может лежать в одном
файле с офлайновой. BuildKit-специфика (`--build-context`, `--output`,
`RUN --mount`, `RUN --network`) не используется нигде — собирается и старым docker.

Папка переносится в закрытый контур как есть.

## Закрытый контур

* `conf/maven-settings.xml` (см. `conf/maven-settings.xml.example`) — nexus
  вместо maven central;
* `conf/yarnrc.yml` (см. `conf/yarnrc.yml.example`) — nexus вместо npm registry;
* p2-репозитории (`repo.dbeaver.net`, eclipse) tycho качает мимо maven-mirrors —
  на шаге `make deps` их хосты должны быть доступны или отзеркалены с
  переопределением URL:
  `make deps MAVEN_ARGS='-Drepo.p2.dbeaver-ce.url=... -Declipse-repo-url=...'`.

## Патчи

`patches/{cloudbeaver,dbeaver,dbeaver-common}/*.diff` накатываются на
соответствующее дерево (`patch -p1`) после распаковки, до сборки.

## Быстрая пересборка при разработке

`fast-rebuild.sh` — точечная пересборка одного бандла внутри работающего
контейнера (секунды вместо полного `make build`), см. комментарии в скрипте.
Полная сборка через Makefile нужна для релизных образов.
