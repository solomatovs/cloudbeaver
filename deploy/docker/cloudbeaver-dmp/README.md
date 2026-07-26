# cloudbeaver (форк dmp) — сборщик docker-образа

Сборка форка CloudBeaver из исходников в стиле общей системы сборки
astra-linux-based (`/app/docker/compose/astra-linux-based`): Makefile +
многостадийный Dockerfile, исходники качаются заранее в `artifacts/src`
(offline-подход), тулчейн — собственные базовые образы `dmp/*`.

## Откуда берутся исходники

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
make help           # список целей и текущая цепочка
make deps           # версии зависимостей из исходников (для переноса в DEPS)
make all            # sources + dist + build + test
make build          # только образ dmp/cloudbeaver:<версия>
```

Исходники скачиваются только по тегу `dmp-<версия>`. Сборка из локальных
рабочих деревьев (без GitHub, для цикла «правка → сборка → проверка») —
соседний проект [`cloudbeaver-dmp-local`](../cloudbeaver-dmp-local/README.md),
он переиспользует здешний Dockerfile.

Новая версия: добавить `<версия>` в `VERSION_CHAIN`, завести строку
`DEPS_<версия>` (подсказки — `make deps VERSION=<версия>`), протегировать все
три форка `dmp-<версия>`.

## Закрытый контур

* `artifacts/maven-settings.xml` (см. `maven-settings.xml.example`) — nexus
  вместо maven central;
* `artifacts/yarnrc.yml` (см. `yarnrc.yml.example`) — nexus вместо npm registry;
* p2-репозитории (`repo.dbeaver.net`, eclipse) tycho качает мимо maven-mirrors —
  их надо отзеркалить и переопределить URL:
  `make build MAVEN_ARGS='-Drepo.p2.dbeaver-ce.url=... -Declipse-repo-url=...'`.

## Патчи

`patches/{cloudbeaver,dbeaver,dbeaver-common}/*.diff` накатываются на
соответствующее дерево (`patch -p1`) после распаковки, до сборки.

## Быстрая пересборка при разработке

`fast-rebuild.sh` — точечная пересборка одного бандла внутри работающего
контейнера (секунды вместо полного `make build`), см. комментарии в скрипте.
Полная сборка через Makefile нужна для релизных образов.
