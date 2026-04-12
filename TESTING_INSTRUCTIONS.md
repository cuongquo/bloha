# Инструкции базового тестирования - Invisible Gateway

## ✅ Что готово:
- ✅ Flutter UI
- ✅ Kotlin интеграция
- ✅ C++ ProotRunner код
- ✅ Alpine Linux rootfs (2.4 MB)
- 🔄 APK - собирается сейчас

## 📱 Как установить и тестировать

### Step 1: Дождитесь когда соберётся APK

```bash
# Когда сборка завершится, проверьте:
ls -lh android/app/build/outputs/apk/debug/app-debug.apk
```

### Step 2: Установите на устройство

```bash
# Убедитесь что устройство подключено
adb devices

# Установите APK
adb install -r android/app/build/outputs/apk/debug/app-debug.apk

# Или просто перетащите APK на устройство и установите
```

### Step 3: Откройте приложение и проверьте UI

```bash
# Смотрите логи
adb logcat "*:S" GatewayMethodChannel:D MainActivity:D

# В приложении должны видеть:
# ✅ Экран с иконкой + статус "Disconnected"
# ✅ Три input поля: Server, Private Key, Public Key
# ✅ Кнопка "Connect" (зелёная)
# ✅ Инструкции внизу
```

### Step 4: Проверьте Flutter ↔ Kotlin communication

```bash
# Нажмите "Connect" и проверьте логи:
adb logcat GatewayVpnService:D "*:S"

# Ожидайте увидеть:
# ✅ [GatewayVpnService] Starting VPN service...
# ✅ Диалог Android VPN (запросит permission)
```

### Step 5: Разрешьте VPN permission

На устройстве:
1. Нажмите "OK" на диалоге VPN
2. Приложение должно перейти в состояние "Connecting..."
3. Проверьте статус в логах

## 🔍 Как отладить проблемы

### Приложение не запускается
```bash
# Проверьте логи на краши:
adb logcat "*:E" "*:S"

# Типичные ошибки:
# "Cannot load native library" → проблема с C++ компиляцией
# "ClassNotFound: GatewayMethodChannel" → проблема с Kotlin кодом
```

### Не появляется VPN диалог
```bash
# Проверьте разрешения в AndroidManifest:
grep -A 5 "BIND_VPN_SERVICE" android/app/src/main/AndroidManifest.xml

# Проверьте что сервис зарегистрирован:
grep -A 3 "GatewayVpnService" android/app/src/main/AndroidManifest.xml
```

### ProotRunner ошибки (будут позже)
```bash
# Когда добавите proot-arm64 бинарь:
adb logcat ProotRunner:D ProotJNI:D "*:S"

# Типичные ошибки:
# "Proot binary not found" → положите proot-arm64 в assets
# "Rootfs extraction failed" → проверьте proot-rootfs.tar.xz
```

## 📊 Ожидаемые результаты

### SUCCESS (что должно работать сейчас):
- ✅ Приложение стартует без крашей
- ✅ UI отображается корректно
- ✅ Можно вводить текст в поля
- ✅ Нажата кнопка "Connect" → появляется VPN диалог

### TODO (не работает без proot-arm64):
- ❌ Контейнер не запускается (нет бинаря)
- ❌ VPN не подключается (нет контейнера)
- ❌ Трафик не маршрутируется (нет контейнера)

## 🔧 Следующие шаги

### Получить настоящий proot-arm64 бинарь

**Способ 1: Скачать готовый** (если GitHub доступен):
```bash
cd android/app/src/main/assets
wget https://github.com/termux/proot/releases/download/v5.2.1/proot-arm64 \
  -O proot-arm64-temp

# Проверить что это реальный бинарь (не HTML):
file proot-arm64-temp

# Если OK, переименовать:
mv proot-arm64-temp proot-arm64
chmod +x proot-arm64
```

**Способ 2: Собрать с Android NDK** (сложно):
```bash
# Требует Android NDK для ARM64 кросс-компиляции
# Инструкции: https://github.com/termux/proot#building
```

**Способ 3: Использовать Termux контейнер**:
```bash
# Запустить Ubuntu в контейнере и собрать там
docker run -it ubuntu:24.04
# cd /tmp && git clone https://github.com/termux/proot.git
# ... и следовать инструкциям сборки
```

### Когда будет proot бинарь:

```bash
# 1. Поместить в assets:
cp /path/to/proot-arm64 android/app/src/main/assets/

# 2. Пересобрать APK:
cd android && ./gradlew clean assembleDebug

# 3. Переустановить:
adb install -r android/app/build/outputs/apk/debug/app-debug.apk

# 4. Протестировать полный функционал:
adb logcat ProotRunner:D "*:S"
```

## 🐛 Известные проблемы

1. **proot-arm64 - stub файл** 
   - Текущий файл - минимальный ELF заголовок для тестирования
   - Нужна реальная версия для полного функционала

2. **ProotRunner не интегрирована**
   - Код написан, но не вызывается в TunnelManager
   - Интеграция планируется после базового тестирования UI

3. **Keine реальная WireGuard конфигурация**
   - UI позволяет вводить параметры, но они не используются
   - Проверяется только что MethodChannel работает

## 📞 Отладка

```bash
# Полные логи всего приложения:
adb logcat

# Только ошибки:
adb logcat "*:E" "*:S"

# Конкретный модуль (например Kotlin):
adb logcat GatewayVpnService:D GatewayMethodChannel:D "*:S"

# Конкретный модуль (C++ ProotRunner - когда интегрируется):
adb logcat ProotRunner:D ProotJNI:D "*:S"

# Очистить логи:
adb logcat -c

# Сохранить логи в файл:
adb logcat > logs.txt &
# ... используйте приложение ...
# Потом Ctrl+C для остановки
```

## ✅ Чек-лист первого тестирования

- [ ] APK собрана без ошибок
- [ ] APK установлена на устройстве
- [ ] Приложение запускается
- [ ] UI видна и интерактивна
- [ ] Можно нажать "Connect"
- [ ] Появляется VPN диалог
- [ ] Нет крашей в логах
- [ ] Логи показывают ожидаемые сообщения

## 🚀 Когда всё это пройдено:

1. Получить настоящий proot-arm64 бинарь
2. Интегрировать ProotRunnerNative в TunnelManager  
3. Интегрировать контейнер PID в GatewayVpnService
4. Полное тестирование с реальным VPN сервером
5. Проверка на детектирование YourVPNDead

---

**Дата**: 11 апреля 2026
**Версия**: Базовая (до интеграции Proot)
**Статус**: Готово к установке и UI тестированию
