# C4-PlantUML — локальная копия шаблонов

Шаблоны [C4-PlantUML](https://github.com/plantuml-stdlib/C4-PlantUML) версии
**2.11.0**, скопированные в репозиторий, чтобы рендеринг диаграмм не зависел от
доступа к `raw.githubusercontent.com` (локальная сборка, CI, офлайн).

| Файл | Назначение |
| --- | --- |
| `C4.puml` | Базовые процедуры и стили |
| `C4_Context.puml` | Диаграмма контекста |
| `C4_Container.puml` | Диаграмма контейнеров |
| `C4_Component.puml` | Диаграмма компонентов |

Источник: `https://github.com/plantuml-stdlib/C4-PlantUML/tree/v2.11.0`.
Лицензия — MIT, текст в [LICENSE](LICENSE).

## Что изменено при копировании

Только один фрагмент в `C4_Context.puml`, `C4_Container.puml` и
`C4_Component.puml`: условный импорт

```plantuml
!if %variable_exists("RELATIVE_INCLUDE")
  !include ./C4.puml
!else
  !include https://raw.githubusercontent.com/.../C4.puml
!endif
```

заменён на безусловный локальный `!include ./C4.puml`. Содержимое шаблонов не
менялось.

## Обновление

1. Скачать файлы новой версии из репозитория C4-PlantUML.
2. Повторить замену условного импорта на локальный.
3. Перерисовать диаграммы: `make diagrams`.
4. Проверить diff SVG и закоммитить шаблоны вместе с диаграммами.
