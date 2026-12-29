[![HaswellCore Java 27](logo.png)](logo.png)
### Что такое HaswellCore Java 27?

**HaswellCore Java 27** — это fork проекта [Crucible](https://github.com/CrucibleMC/Crucible),
серверная реализация CraftBukkit и Forge для версии 1.7.10,
представляющая возможность загружать модификации Forge и плагины Bukkit одновременно.

Мы продолжаем развивать идею Crucible: закрываем просчёты, оставленные предшественником,
расширяем поддержку для тех, кто всё ещё использует 1.7.10, добавляем поддержку давно
не работающих модов и плагинов и исправляем серьёзные ошибки по мере их появления.

Преимущества:
+ Корректная/стабильная сборка на всех системах
+ Ряд исправлений ошибок
+ Улучшения производительности
+ Обновлённые библиотеки для поддержки новых плагинов
* Реализован TimingsV2
* Поддержка Java 8–27 (с использованием встроенной версии [lwjgl3ify](https://github.com/GTNewHorizons/lwjgl3ify))
+ Бэкпорт Bukkit API (некоторые API требуют сопутствующего мода [NecroTempus](https://github.com/CrucibleMC/NecroTempus))
+ Ещё изменения можно посмотреть в changelog релизов [releases](https://github.com/CrucibleMC/Crucible/releases).

## Требования к сборке
* JDK Java 27
* Определена переменная `JAVA_HOME` в вашей ОС

## Настройка рабочего каталога
* Получение проекта
  * Вы можете использовать IDE или клонировать из консоли:
  `git clone https://github.com/CrucibleMC/Crucible.git`
* Создание рабочего каталога
  * Чтобы создать рабочий каталог, просто выполните команду: `./gradlew setupCrucible`
  * Чтобы создать патчи с внесёнными изменениями, выполните: `./gradlew genPatches`
* Сборка
  * Прежде чем собирать, необходимо сначала настроить рабочий каталог!
  * Для сборки дистрибутивных пакетов выполните команду: `./gradlew buildPackages`
  * Дистрибутивный пакет будет находиться в `build/distributions`
* Обновление источников
  * Обновить источники: `git pull origin master`
  * Создать рабочий каталог заново: `./gradlew clean setupCrucible`

## Полезные ссылки
+ [Документация Crucible](https://cruciblemc.github.io/docs/) — всё о Crucible.
+ [Discord](https://discord.gg/jWSTJ4d) — присоединяйтесь к нашему Discord для получения помощи по настройке сервера или просто чтобы пообщаться.

## Благодарности
* [Crucible](https://github.com/CrucibleMC/Crucible) — исходный проект, от которого мы форкнулись
* [Thermos](https://github.com/CyberdyneCC/Thermos) — исходный проект Crucible
* [Spigot](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/spigot/browse) — ряд улучшений по сравнению с Bukkit
* [Paper](https://github.com/PaperMC/Paper) — ряд улучшений по сравнению с Spigot
* [lwjgl3ify](https://github.com/GTNewHorizons/lwjgl3ify) — поддержка Java 9+

## Отдельная благодарность

### JetBrains
[<img src="https://resources.jetbrains.com/storage/products/company/brand/logos/jb_beam.png" alt="JetBrains Logo (Main) logo." width="100">](https://www.jetbrains.com)

За поддержку разработки HaswellCore Java 27 через предоставленный [Open Source License](https://jb.gg/OpenSourceSupport).
