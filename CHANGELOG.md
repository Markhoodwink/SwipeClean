# История изменений

## [0.1.0] — Этап 0: Каркас проекта, разрешения и корзина MediaStore

### Добавлено
- Инициализирован Android-проект **SwipeClean** (`ru.markkun.swipeclean`, `minSdk = 30`, `targetSdk = 35`) на Kotlin + Jetpack Compose + Material 3 (Dynamic Color для Android 12+).
- Настроен каталог версий `gradle/libs.versions.toml`, KSP и ручной контейнер зависимостей (`AppContainer`).
- Создана база данных Room (`SwipeCleanDatabase`, таблица `media_index`, `MediaIndexEntity`, `MediaIndexDao`, `MediaConverters`).
- Реализована обработка разрешений для Android 11–15+ (`MediaPermissionHelper`, `MediaPermissionState`): полный доступ, частичный доступ (Android 14+ «только выбранные фото») и отказ в доступе.
- Реализовано безопасное чтение галереи через `MediaStoreDataSource` (`IS_TRASHED = 0 AND IS_PENDING = 0`) с резервным определением даты через `MediaDateResolver` (`DATE_TAKEN` -> `DATE_ADDED * 1000`).
- Реализовано пакетное перемещение в корзину через `MediaStore.createTrashRequest` (`TrashRequestHelper`) с системным диалогом подтверждения.
- Добавлен экран проверки Этапа 0 (`Stage0Screen`) на русском языке: сводка галереи, баннер частичного доступа, сетка миниатюр через Coil (320×320), мультивыбор и нижняя панель действий.
- Добавлены JVM unit-тесты и CI-пайплайн GitHub Actions с публикацией debug APK в pre-release `latest-debug`.
