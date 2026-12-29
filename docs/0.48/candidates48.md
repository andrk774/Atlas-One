# Нейроперевод редких языков для Android

В файле `candidates48.tsv` сопоставлены 56 кодов каталога «Атлас One», для которых не подошёл штатный словарь NLLB-200. Знак «–» в таблице означает, что в конкретном источнике не найдено точного соответствия. Для вариантов с указанной письменностью требовалась отдельная метка. Например, `tlh` без указания письменности не служит подтверждением `tlh-Piqd`. Для языков без уточнения письменности приняты совпадающие коды ISO 639 и их латинские варианты. Звёздочкой отмечена замена общего кода марийского его луговым вариантом.

Совпадение метки показывает кандидата для проверки. Для проверки качества полезны тесты с носителями в обе стороны с учётом письменности. В этом обзоре изучались карточки и словари. В сборку включены NLLB и обе модели OPUS-MT. Остальные кандидаты оценены по опубликованным сведениям.

| Кандидат | Совпадений из 56 | Основание |
|---|---:|---|
| [OPUS-MT → английский](https://huggingface.co/Helsinki-NLP/opus-mt-mul-en) и [из английского](https://huggingface.co/Helsinki-NLP/opus-mt-en-mul) | 13 + 1 вариант | Коды исходного языка в описании и целевые метки вида `>>id<<` в [словаре](https://huggingface.co/Helsinki-NLP/opus-mt-en-mul/blob/main/vocab.json). Ещё у 9 есть совпадение только в описании входного языка. |
| [MADLAD-400 3B](https://huggingface.co/google/madlad400-3b-mt) | 37 | Целевые метки в [токенизаторе](https://huggingface.co/google/madlad400-3b-mt/blob/main/tokenizer.json). В карточке 37 совпадений с другим составом. Например, `ach` и `pam` есть в карточке, а цельных токенов `<2ach>` и `<2pam>` не обнаружено. После OPUS остаётся 29 дополнительных кандидатов. [Файл Q2_K](https://huggingface.co/google/madlad400-3b-mt/tree/main) занимает 965 486 240 байт. |
| [OmniTranslate 1.1](https://huggingface.co/MihaiPopa-1/OmniTranslate-1.1) | 31 | Метки ISO в карточке. Автор сообщает об экспериментальном качестве, результаты для обоих направлений не приведены. |
| [TranslateGemma 4B](https://huggingface.co/mlx-community/translategemma-4b-it-4bit/blob/main/chat_template.jinja) | 16 | Коды в шаблоне запроса. [Google](https://blog.google/innovation-and-ai/technology/developers-tools/translategemma) сообщает о проверке на наборе из 55 языков. |
| [M2M-100](https://huggingface.co/facebook/m2m100_418M) | 2 | В списке есть бретонский и фризский. |

## Отдельные модели

- [Sunbird NLLB 1.3B](https://huggingface.co/Sunbird-experimental/nllb1.3b-67languages) приводит двунаправленные результаты перевода с английского для ачоли и рукига. Метки стандартного NLLB там переназначены. К исходному NLLB такие соответствия неприменимы. Лицензия CC BY-NC 4.0.
- Для га существуют модели [en → gaa](https://huggingface.co/Helsinki-NLP/opus-mt-en-gaa) и [gaa → en](https://huggingface.co/Helsinki-NLP/opus-mt-gaa-en). В карточках приведены результаты на JW300.
- Для мейтейского письма указан код `mni_Mtei` в [IndicTrans2](https://huggingface.co/ai4bharat/indictrans2-indic-en-dist-200M/blob/main/README.md). Доступ к весам через запрос.
- [OPUS-MT Bible](https://huggingface.co/Helsinki-NLP/opus-mt-tc-bible-big-mul-mul) содержит сотни меток. Авторы прямо предупреждают, что многие пары могут вовсе не работать.
- Для клингонского [адаптер NLLB](https://huggingface.co/MihaiPopa-1/NLLB-200-Distilled-600M-Klingon) заявляет `tlh_Latn`. Отдельного подтверждения перевода на письме pIqaD в проверенных моделях нет.

Ни один из рассмотренных источников не подтверждает перевод произвольного текста на всех 233 кодах в обоих направлениях.
