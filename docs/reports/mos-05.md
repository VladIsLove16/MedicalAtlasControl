# Лабораторная работа № 5

**Дисциплина:** Мобильные операционные системы

**Тема:** Локальное хранение данных о бракованных товарах

**Проект:** Medical Atlas Control — «Пульт ведущего»

**Исполнитель:** Перевозчиков Владислав Юрьевич

**Год:** 2026

## Цель и задание
Освоить Room, обеспечить установку и снятие локальной отметки, сохранение при перезапуске и отображение актуального статуса. В предметной области Medical Atlas Control «брак» заменён отметкой «Требует проверки» у учебного сценария; дополнительно реализовано избранное.

## Ход работы
База medical-atlas.db создаётся Room. Таблицы catalog и catalog_meta представляют кэш внешнего каталога; marks содержит локальные отметки и путь к фото; command_log хранит журнал, notes — заметки. Кэш внешних данных отделён от локальных изменений: обновление каталога не удаляет отметки, привязанные к идентификатору сценария и области хранения. Для демо используется отдельная область, для станции — LAN-адрес и порт. Источник сетевого каталога остаётся Unity, Room является кэшем, а не новым источником истины.

## Листинг 1 — фрагменты модели и DAO

```kotlin
@Entity(tableName = "catalog", primaryKeys = ["scope", "id"])
data class CatalogRow(val scope: String, val id: String, val title: String,
@Entity(tableName = "catalog_meta")
data class CatalogMeta(@PrimaryKey val scope: String, val name: String, val updatedAt: Long)
@Entity(tableName = "marks", primaryKeys = ["scope", "scenarioId"])
data class MarkRow(val scope: String, val scenarioId: String, val favorite: Boolean = false,
                   val needsReview: Boolean = false, val photo: String? = null)
@Entity(tableName = "command_log", indices = [Index(value = ["scope", "time"])])
data class LogRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val scope: String,
@Entity(tableName = "notes")
data class NoteRow(@PrimaryKey val scope: String, val text: String)
    @Query("SELECT * FROM marks WHERE scope = :scope")
    abstract fun marks(scope: String): List<MarkRow>
    @Query("SELECT * FROM marks WHERE scope = :scope AND scenarioId = :id")
    abstract fun mark(scope: String, id: String): MarkRow?
    abstract fun putMark(row: MarkRow)
```

Фрагменты приведены выборочно; полный компилируемый листинг доступен по ссылке.

## Проверка и результат
В деморежиме включили отметку у сценария cardiac и добавили изображение. До и после остановки процесса и холодного запуска выборка из marks дала needsReview = 1 и непустую ссылку на файл. В таблице catalog осталось 18 демонстрационных записей. После удаления изображения и снятия отметки оба признака стали равны нулю. Все девять инструментальных тестов AtlasDaoTest прошли, включая повторное открытие базы и замену кэша.

[FIG:mos-05-mark.png|Рисунок 1 — Отметка «Требует проверки»]

[FIG:mos-05-room.png|Рисунок 2 — Таблицы и выборка SQLite из базы Room после запуска]

## Вывод
Локальные данные отделены от сетевого каталога, отметки сохраняются в Room между запусками; реализация соответствует цели работы с изменённой предметной областью.

## Исходный код
[AtlasDatabase.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/data/AtlasDatabase.kt); [ControlViewModel.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/main/java/com/example/medicalatlascontrol/ControlViewModel.kt); [AtlasDaoTest.kt](https://github.com/VladIsLove16/MedicalAtlasControl/blob/7d466a88f83fb0610a7314535a262d5432dc1add/app/src/androidTest/java/com/example/medicalatlascontrol/AtlasDaoTest.kt).
