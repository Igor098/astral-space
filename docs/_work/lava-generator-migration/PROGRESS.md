# Lava Generator Mk I — прогресс

## 2026-12-19 — старт

Создана отдельная ветка `feature/lava-generator-migration` от main [a13e7cb](https://github.com/Igor098/astral-space/commit/a13e7cbee6788ca894401ede4bc6975b86132a60). Fluid System слит: сравнение с итоговым коммитом [caaa14e](https://github.com/Igor098/astral-space/commit/caaa14e8836928a581a3ba3e81d2e401f2e54864) показывает один merge-коммит впереди, изменений файлов нет.

Подтверждённая регрессия предыдущей поставки — 265/265 обязательных GameTests, 3.348 s; unit-тесты и Javadoc пройдены. На момент создания ветки CI main ещё выполнялся: [Build #50461212405](https://github.com/Igor098/astral-space/actions/runs/50461212405). Нового независимого прогона на текущей ветке не было.

По базовым исходникам проверены наследование LavaGeneratorBlockEntity от BlockEntity и константы: LAVA_CAPACITY=8000, ENERGY_CAPACITY=120000, LAVA_PER_CYCLE=100, BURN_DURATION_TICKS=500. CoalGeneratorBlockEntity использует общую AbstractGeneratorBlockEntity и регистрирует ресурсного участника. Это стартовая сверка, не полный аудит зависимостей и тестов.

Канонические спецификации и предварительный рабочий план зафиксированы. Production и тесты не изменены. Следующий шаг — аудит текущей серверной реализации, общей генераторной базы и существующих регрессий, затем согласование первого блока миграции.
