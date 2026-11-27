# DonatRoulette (Purpur 1.21.11)

Автор: **zrodisv**

Плагин экранной рулетки (ActionBar + Title/Subtitle у всех игроков онлайн без открытия GUI-меню) для серверов **Purpur 1.21.11** (Java 21).

## Команды
- `/roulette start <ник> <сумма>` — рулетка поинтов/валюты через команду из конфига (по умолчанию `p give %player% %amount%`), пример: `/roulette start riliks 100`.
- `/roulette start donate` или `/roulette start donate <ранг1> <ранг2> ...` — рулетка привилегий.
- `/roulette reload` — перезагрузить `config.yml`.
- `/roulette cancel` — отменить активную рулетку.

## Сборка
```bash
mvn clean package
```
