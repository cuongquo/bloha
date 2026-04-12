# Proot + Alpine Linux Setup для Invisible Gateway

Этот документ описывает как собрать Alpine Linux контейнер с AmneziaWG 2.0 для встраивания в Android приложение.

## Что нужно

- Linux хост (Ubuntu/Debian)
- ~2 GB свободного места
- 30-60 минут времени

## Шаг 1: Установить Buildroot

```bash
# Скачать Buildroot
wget https://buildroot.org/downloads/buildroot-2024.02.tar.gz
tar xzf buildroot-2024.02.tar.gz
cd buildroot-2024.02

# Инициализировать конфиг для Alpine
make BR2_EXTERNAL=../br2_external allyesconfig
```

## Шаг 2: Конфигурация Buildroot для Alpine

Создать файл `br2_external/configs/alpine_config`:

```
BR2_CCACHE=y
BR2_TARGET_ROOTFS_TAR_XZ=y
BR2_TARGET_ROOTFS_TAR_XZ_LZMA=y
BR2_INIT_SYSV=y
BR2_SYSTEM_BIN_SH_BASH=y
BR2_PACKAGE_BUSYBOX_SHOW_OTHERS=y
BR2_PACKAGE_BUSYBOX=y
BR2_PACKAGE_ALPINE_BASE=y
BR2_PACKAGE_OPENSSL=y
BR2_PACKAGE_CA_CERTIFICATES=y
BR2_PACKAGE_CURL=y
BR2_PACKAGE_WGET=y
BR2_PACKAGE_WIREGUARD_TOOLS=y
BR2_PACKAGE_IPV6=y
BR2_PACKAGE_IPROUTE2=y
```

## Шаг 3: Добавить AmneziaWG package в Buildroot

Создать `br2_external/package/amneziawg/amneziawg.mk`:

```makefile
AMNEZIAWG_VERSION = v0.0.20240101
AMNEZIAWG_SITE = https://github.com/amnezia-vpn/amneziawg-linux-suppl/releases/download/$(AMNEZIAWG_VERSION)
AMNEZIAWG_SOURCE = amneziawg-linux-x86_64-static-$(AMNEZIAWG_VERSION).tar.gz
AMNEZIAWG_LICENSE = MIT
AMNEZIAWG_LICENSE_FILES = LICENSE

define AMNEZIAWG_INSTALL_TARGET_CMDS
    $(INSTALL) -D -m 755 $(@D)/wg /usr/bin/wg
    $(INSTALL) -D -m 755 $(@D)/wg-quick /usr/bin/wg-quick
endef

$(eval $(generic-package))
```

## Шаг 4: Собрать image

```bash
make BR2_EXTERNAL=../br2_external -C buildroot-2024.02

# Результат будет в:
# output/images/rootfs.tar.xz (~40-50 MB compressed)
```

## Шаг 5: Распаковать и разместить в приложении

```bash
# Распаковать
cd output/images
tar xf rootfs.tar.xz
# Результат: ~140 MB распакованного корневой системы

# Скопировать в приложение
cp -r . /home/ilya/Документы/Projects/bloha_jump/android/app/src/main/assets/proot-rootfs/
```

## Шаг 6: Собрать Proot бинарь для Android

```bash
git clone https://github.com/termux/proot.git
cd proot/src
# Отредактировать Makefile для Android ARM64
./build-arm64.sh
# Результат: proot бинарь для ARM64
```

## Результат

```
android/app/src/main/assets/
├── proot-rootfs/          (~140 MB распакованный)
│   ├── bin/
│   ├── etc/
│   │   └── wg-quick/
│   ├── usr/
│   │   ├── bin/
│   │   │   ├── wg
│   │   │   └── wg-quick
│   │   └── lib/
│   └── var/
│
└── proot-arm64           (~5 MB)
```

## Конфигурация AmneziaWG внутри контейнера

При запуске контейнера создать `/etc/wireguard/wg0.conf`:

```
[Interface]
PrivateKey = <client-private-key>
Address = 10.0.0.2/32
ListenPort = 0

Jc = 4
Jmin = 40
Jmax = 70
H1 = 2077975758
H2 = 2376811283
H3 = 857628902
H4 = 2071262076

[Peer]
PublicKey = <server-public-key>
Endpoint = server.com:51820
AllowedIPs = 0.0.0.0/0
PersistentKeepalive = 25
```

## Проверка размера

```bash
du -sh proot-rootfs/
# Должно быть ~140 MB

ls -lh android/app/src/main/assets/proot*
# proot-rootfs.tar.xz: ~40-50 MB
# proot-arm64: ~5 MB
```

## Альтернатива: Использовать готовый образ

Если сборка занимает слишком много времени, можно:

1. Скачать готовый Alpine Docker image
2. Экспортировать как rootfs
3. Добавить AmneziaWG бинарь вручную

```bash
docker pull alpine:latest
docker run --name alpine-builder alpine:latest /bin/sh -c "apk add wireguard-tools"
docker export alpine-builder > alpine-rootfs.tar
```

---

**Важно:** Размер APK увеличится на ~45-50 MB (compressed). Проверьте что это приемлемо.
