# cloudbeaver — портативный релиз __RELEASE_NAME__

Собран из образа `__IMAGE__`, но операционной системы внутри нет — только то,
что нужно для запуска: java, продукт, jdbc-драйверы и библиотеки шрифтов.
Docker и системная java не нужны, из системы требуется только glibc.

```
__RELEASE_NAME__/
  java/                   JDK, которым собран продукт
  server/                 сам сервер (osgi-плагины, launcher)
  web/                    собранный фронтенд
  drivers/                jdbc-драйверы
  lib/                    libfontconfig и libfreetype из образа
  fonts/                  конфигурация fontconfig
  conf/                   настройки — правятся руками
    cloudbeaver.conf      параметры сервера
    initial-data.conf     начальные пользователи и роли
    initial-data-sources.conf  начальные подключения
    logback.xml           логирование
  cloudbeaver.env         переменные окружения (пути релиза, память, порт) —
                          единственное место с путями, unit подключает его
                          через EnvironmentFile
  cloudbeaver.service     unit для systemd
  IMAGE.txt               из какого образа собран
```

Рабочие данные в релизе не лежат: встроенная БД, подключения и метаданные
пишутся в `CLOUDBEAVER_WORKSPACE` (по умолчанию `/var/lib/cloudbeaver`).

## Перенос на сервер

```sh
tar -C .. -czf __RELEASE_NAME__.tar.gz __RELEASE_NAME__      # на машине сборки
scp __RELEASE_NAME__.tar.gz server:/tmp/
ssh server 'mkdir -p /opt && tar -C /opt -xzf /tmp/__RELEASE_NAME__.tar.gz'
```

Версионирование — каталогами. Релизы независимы: `conf/`, `cloudbeaver.env` и
каталог данных переносятся из старого в новый как есть.

## Установка

1. Проверить `cloudbeaver.env`: порт, память JVM, каталог данных.
2. Поставить службу:
   ```sh
   useradd -r -s /usr/sbin/nologin cloudbeaver
   chown -R cloudbeaver: __INSTALL_DIR__ /var/lib/cloudbeaver
   cp cloudbeaver.service /etc/systemd/system/
   systemctl daemon-reload
   systemctl enable --now cloudbeaver
   journalctl -u cloudbeaver -f
   ```
3. Открыть web-UI и пройти мастер начальной настройки (первый запуск).

Запустить руками, тем же окружением и без systemd (например чтобы посмотреть
вывод при разборе проблемы):

```sh
set -a; . ./cloudbeaver.env; set +a
./run-cloudbeaver-server.sh -data "$CLOUDBEAVER_WORKSPACE"
```

## Если каталог релиза другой

Пути прописаны на `__INSTALL_DIR__` в двух файлах — `cloudbeaver.env` и unit.
Проще всего собрать релиз сразу под нужный путь
(`make extract INSTALL_DIR=<путь>`), но можно и переписать на месте:

```sh
sed -i 's|__INSTALL_DIR__|/новый/путь|g' cloudbeaver.env cloudbeaver.service
```

## Настройки

Почти каждое значение в `conf/cloudbeaver.conf` записано как
`${CLOUDBEAVER_X:по умолчанию}`, поэтому меняется переменной в `cloudbeaver.env`
без правки файла: порт (`CLOUDBEAVER_WEB_SERVER_PORT`), путь
(`CLOUDBEAVER_ROOT_URI`), https (`CLOUDBEAVER_FORCE_HTTPS`), язык
(`CLOUDBEAVER_CORE_LOCALIZATION`) и прочие.

## Что может понадобиться доустановить

Ничего: java, драйверы и библиотеки шрифтов лежат в релизе, из системы нужен
только glibc. Внешним остаётся то, что и должно быть системным:

| зачем | debian/ubuntu |
|---|---|
| корневые сертификаты для https-подключений | `ca-certificates` |
| kerberos-утилиты для отладки (`kinit`, `klist`) | `krb5-user` |

`krb5.conf` и keytab берутся с сервера по системным путям — библиотеки kerberos
внутри java.

Проверить, чего не хватает библиотекам релиза:

```sh
LD_LIBRARY_PATH=lib ldd java/bin/java | grep 'not found'
```

## Что где лежит

| что | путь |
|---|---|
| java | `java/bin/java` |
| плагины сервера, launcher | `server/plugins` |
| jdbc-драйверы | `drivers/` |
| фронтенд | `web/` |
| настройки сервера | `conf/cloudbeaver.conf` |
| встроенная БД (пользователи, права, история) | `$CLOUDBEAVER_WORKSPACE/.data` |
| подключения из UI | `$CLOUDBEAVER_WORKSPACE/GlobalConfiguration/.dbeaver/data-sources.json` |
| состояние платформы | `$CLOUDBEAVER_WORKSPACE/.metadata` |
