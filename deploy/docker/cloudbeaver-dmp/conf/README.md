# cloudbeaver — портативный релиз $RELEASE_NAME

Собран из образа `$IMAGE`, но операционной системы внутри нет — только то,
что нужно для запуска: java, продукт и jdbc-драйверы. Docker и системная java
не нужны; из системы нужен glibc + fontconfig со шрифтами (java использует их
для рендера) — см. раздел «Что понадобится на сервере».

```
$RELEASE_NAME/
  cloudbeaver/            сам сервер (osgi-плагины, launcher, web, drivers)
  third/java              JDK, которым собран продукт (свой, не системный)
  etc/
    cloudbeaver.env       переменные окружения — единственное место с путями;
                          unit подключает его через EnvironmentFile
  cloudbeaver.env         копия etc/cloudbeaver.env рядом (для запуска руками)
  cloudbeaver.service     unit для systemd
  README.md               этот файл
  IMAGE.txt               из какого образа собран
```

Рабочие данные в релизе не лежат: встроенная БД, подключения и метаданные
пишутся в `CLOUDBEAVER_WORKSPACE` (по умолчанию `/var/lib/cloudbeaver`).

## Перенос на сервер

```sh
tar -C .. -czf $RELEASE_NAME.tar.gz $RELEASE_NAME             # на машине сборки
scp $RELEASE_NAME.tar.gz server:/tmp/
ssh server 'mkdir -p /opt && tar -C /opt -xzf /tmp/$RELEASE_NAME.tar.gz'
```

Версионирование — каталогами. Релизы независимы: настройки и каталог данных
переносятся из старого в новый как есть.

## Установка

1. Проверить `cloudbeaver.env`: порт, память JVM, каталог данных.
2. Поставить службу:
   ```sh
   useradd -r -s /usr/sbin/nologin cloudbeaver
   chown -R cloudbeaver: $APP_PATH /var/lib/cloudbeaver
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
cd cloudbeaver
./run-cloudbeaver-server.sh -data "$CLOUDBEAVER_WORKSPACE"
```

Скрипт запуска ищет `conf/` и `server/` относительно текущего каталога,
поэтому запускать нужно из `cloudbeaver/` (unit в `cloudbeaver.service` уже
так настроен — `WorkingDirectory=$APP_PATH/cloudbeaver`).

## Если каталог релиза другой

Пути прописаны на `$APP_PATH` в двух файлах — `cloudbeaver.env` и unit.
Проще всего собрать релиз сразу под нужный путь (`make extract OUT=...`), но
можно и переписать на месте:

```sh
sed -i "s|$APP_PATH|/новый/путь|g" cloudbeaver.env cloudbeaver.service
```

## Настройки

Почти каждое значение в `cloudbeaver/conf/cloudbeaver.conf` записано как
`${CLOUDBEAVER_X:по умолчанию}`, поэтому меняется переменной в `cloudbeaver.env`
без правки файла: порт (`CLOUDBEAVER_WEB_SERVER_PORT`), путь
(`CLOUDBEAVER_ROOT_URI`), https (`CLOUDBEAVER_FORCE_HTTPS`), язык
(`CLOUDBEAVER_CORE_LOCALIZATION`) и прочие.

## Что понадобится на сервере

В релизе — своя java и драйверы; из системы нужны обычные пакеты:

| зачем | debian/ubuntu |
|---|---|
| шрифты для java (рендер отчётов, метаданных) | `fontconfig fonts-dejavu` |
| локаль `en_US.UTF-8` (см. `LANG` в env) | `locales` (и `locale-gen en_US.UTF-8`) |
| корневые сертификаты для https-подключений | `ca-certificates` |
| kerberos-утилиты для отладки (`kinit`, `klist`) | `krb5-user` |

Установка:

```sh
apt install -y fontconfig fonts-dejavu locales ca-certificates
locale-gen en_US.UTF-8
```
