# DonatRoulette (Purpur 1.21.11)

Готовый Maven-проект плагина **DonatRoulette** для серверов **Purpur 1.21.11** (Java 21).

## Команды
- `/roulette start <ник> <сумма>` — рулетка на валюту/баланс (например: `/roulette start riliks 1000`).
- `/roulette start donate <ранг1> <ранг2> ...` — рулетка привилегий (например: `/roulette start donate dragon bull tiger bunyy rabbit pegas dadmin downer`).
- `/roulette reload` — перезагрузить `config.yml`.
- `/roulette cancel` — отменить активную рулетку.

## Сборка
```bash
mvn clean package
```
Готовый плагин появится в `target/DonatRoulette-1.1.0.jar`. Поместите его в папку `plugins/` сервера Purpur 1.21.11.
