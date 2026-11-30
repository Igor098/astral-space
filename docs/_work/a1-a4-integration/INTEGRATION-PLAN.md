# План интеграции A.1–A.4

Рабочий план из сравнительного аудита 2026-11-30; разбивка использована в серии с последовательным ревью владельца; текущий статус — в PROGRESS.md. Решения A.1–A.4 уже согласованы, план их размещения — не новый архитектурный контракт.

Пути в таблице относительно docs/architecture/machines/, кроме явно указанных. README реестра и ссылки обновлять вместе с затронутыми документами при необходимости, чтобы не создавать битые ссылки. Номера 029/030 сохранены; 031 не создан (его содержание распределено по Game Design, спецификации Coal, существующим ADR, плану). Это вопрос организации, а не отказ от решений.

| № | Сообщение коммита | Объём и критерий готовности |
|---|---|---|
| 01 | docs: define Coal Generator Mk I target gameplay contract | docs/design/astral_space_game_design_v0_2.md и generators/coal-generator-mk1.md: A.1, целевой баланс отдельно от кода, порты/ориентация, топливо, пауза, границы; технические детали GUI/NBT уточняются в 07. |
| 02 | docs: define item subsystem architecture | resources/item/item-system.md, connections/resource-connections.md, предлагаемый ADR 030: 18 компонентов, 9 согласованных и 9 предварительных, пассивная capability, SERVICE. |
| 03 | docs: introduce shared machine lifecycle architecture | Предлагаемый ADR 029, core/machine-architecture.md: новая общая база, роли, interface и enum на уровне архитектуры; ссылки на полную спецификацию после её создания. |
| 04 | docs: specify machine runtime lifecycle contracts | core/machine-lifecycle.md: A.3.2–A.3.5, сигнатуры, состояние, регистрация, callbacks, ошибки, поворот, инвалидация; поясняющие сценарии из A.3. |
| 05 | docs: redistribute energy machine responsibilities | resources/energy/energy-system.md, energy-port-system.md, generators/generator-system.md, ADR 023/024: A.3.6.1–4, все поля, API, bind, вложенный участник, prepared/ready, физические привязки и события. |
| 06 | docs: align generator and multiblock integration contracts | ADR 027, core/multiblock-system.md, core/redstone-system.md, resources/energy/energy-output-system.md, генератор и ADR 025 при необходимости: специализированные роли, сохранение алгоритмов и общие hooks; не утверждать новые API. |
| 07 | docs: align persistence and synchronization contracts | core/persistence-and-networking.md, core/visual-system.md, generators/coal-generator-mk1.md, ADR 021/025: A.3.6.5, A.1.4, тихое restore, Lava как эталон, GUI/сеть/ModelData, открытые детали. |
| 08 | docs: specify item port rules and policy contracts | resources/item/item-port-system.md: все девять точных контрактов A.4.1–6, исключения, иммутабельность, callback, factory, owner-level DISABLED. |
| 09 | docs: integrate machine lifecycle test requirements | test-matrix.md: все 184 ID A.3 с исходным содержанием, fixtures, 202 исторических сценария обязательной регрессии, не выдавать за новые результаты. По ревью добавлен 09a (унификация в три столбца), без увеличения тематического счётчика. |
| 10 | docs: integrate item port test requirements | test-matrix.md: 196 ID A.4, 141 существующий тестовый метод энергетических аналогов — обязательная регрессия, сохранить прежние ID. |
| 11 | docs: update Coal migration roadmap and open questions | implementation-plan.md, open-questions.md: A.5 следующий после интеграции, A.6–10, точные счётчики и ограничения, старые задачи не дублировать. |
| 12 | docs: finalize A1-A4 architecture integration audit | README.md, glossary.md, references.md, DOCUMENTATION-MANIFEST.md, корневой README и связанные ссылки по необходимости. Проверить все строки TRACEABILITY и исходные спецификации, 181 старый + 380 новых ID, все ADR, отсутствие изменений вне Markdown. |

## Контроль качества

Для каждого коммита: сверить соответствующий раздел источника целиком; проверить diff и ссылки, сохранение текущего/целевого статуса и границ; обновить checkpoint; предоставить SHA и изменения владельцу для ревью. Ориентир 2–5 канонических файлов на коммит, допустимо больше для согласованности, плюс рабочий checkpoint. Если разбивка оставляет противоречия, предложить объединение/перенос связанных изменений, не менять семантику. Проверить 18 исходных файлов PR #8 и оба приложенных источника, не ограничиваться сводкой.

После 12: итоговое ревью владельцем, отдельное удаление временного каталога после фиксации источников и прогресса в канонической документации, PR и слияние по явному согласованию. Затем проектирование A.5, не production.
