# CloudBeaver — релиз __RELEASE_NAME__

Собран из образа `__IMAGE__`. Всё для запуска лежит здесь: `java/` — JDK,
`server/` — продукт, плюс `drivers/`, `web/`, `conf/`, `lib/` и `fonts/`
(библиотеки шрифтов для java). Из системы нужен только glibc.

Каталог релиза — `__INSTALL_DIR__`: под него уже прописаны пути в
`cloudbeaver.env` и `cloudbeaver.service`. Развернуть в другое место —
пересобрать с `make extract INSTALL_DIR=<путь>` либо поправить пути в этих
двух файлах.

```bash
# на сервер
tar -czf release.tar.gz -C .. "$(basename "$PWD")"
# распаковать в __INSTALL_DIR__, дальше:
useradd -r -s /usr/sbin/nologin cloudbeaver
chown -R cloudbeaver: __INSTALL_DIR__

cp __INSTALL_DIR__/cloudbeaver.service /etc/systemd/system/
systemctl daemon-reload && systemctl enable --now cloudbeaver
```

Проверить руками, без службы:
`env $(grep -v '^#' cloudbeaver.env | grep . | xargs) ./run-cloudbeaver-server.sh`

* `cloudbeaver.env` — окружение: пути релиза, память JVM, порт, каталог данных.
* `conf/cloudbeaver.conf` — остальные настройки сервера; почти каждое значение
  в нём переопределяется переменной `CLOUDBEAVER_*` из `cloudbeaver.env`.
* `conf/initial-data.conf`, `conf/initial-data-sources.conf` — начальные
  пользователи и подключения, применяются при первой инициализации.

Рабочие данные (встроенная БД, подключения, метаданные) лежат в
`CLOUDBEAVER_WORKSPACE` — по умолчанию `/var/lib/cloudbeaver`, вне релиза: служба
передаёт этот путь серверу аргументом `-data`. Обновление сводится к
развёртыванию нового каталога и переключению службы, данные остаются на месте.
Каталог должен быть доступен на запись пользователю службы.
