# cloudbeaver (форк dmp) — dev-сборка из локальных чекаутов

Сборка docker-образа CloudBeaver из **текущих рабочих деревьев**
`../../../../{cloudbeaver,dbeaver,dbeaver-common}` — для цикла
«правка кода → собрать → проверить», без пуша и тегов.

Рецепт сборки (Dockerfile) общий с тэговым сборщиком
[`../cloudbeaver-dmp`](../cloudbeaver-dmp/README.md) — здесь только другой
источник исходников и одна версия `local`.

## Использование

```bash
make all        # sources + dist + build + test -> dmp/cloudbeaver:local
make build      # без smoke-теста
make test       # поднять и опросить сервер (порт 18979)
```

## Как устроено

* Тарболы собираются по `git ls-files -co --exclude-standard` — ровно то, что
  отдал бы GitHub по тегу, плюс ещё не закоммиченные файлы. Сборочный мусор,
  игнорируемый git'ом, не попадает — иначе `yarn install --immutable` падает
  на хэшах file:-зависимостей (react-data-grid@file:./artifacts).
* Тарболы детерминированные (`gzip -n`, фиксированный mtime, sort): если дерево
  не менялось, docker-кэш попадает и стадия пропускается целиком.
* Версии p2 и yarn выводятся из исходников автоматически (продукт-дескриптор и
  `packageManager` в webapp/package.json), руками не задаются.
* Кэши maven (`/root/.m2`) и yarn — buildkit cache mounts, общие с тэговым
  сборщиком: повторная сборка бэкенда занимает минуты.

## Закрытый контур

`artifacts/` здесь свой (не общий с cloudbeaver-dmp): nexus-конфиги
`artifacts/maven-settings.xml` и `artifacts/yarnrc.yml` при необходимости
подложить сюда так же, как описано в
[`../cloudbeaver-dmp/README.md`](../cloudbeaver-dmp/README.md).

## Ещё быстрее

Для точечной правки одного java-бандла в уже работающем контейнере есть
`../cloudbeaver-dmp/fast-rebuild.sh` (~5 секунд вместо полной сборки).
