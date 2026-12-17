# Tears — دليل تطبيق migrations على Railway Production

المرجع: تقرير الفحص `local-config/railway-inspection-output.txt` (فحص 10). الخادم MySQL 9.7.4، والقاعدة `railway`.
لم يُنفَّذ أي شيء من هذا الدليل على الإنتاج بعد. **لا تبدأ قبل اجتياز البوابات (Gates) بالترتيب.**

**حالة 2026-12-17** (التفاصيل في `12_prodcopy_test_report.md`): G3 و G4 و G6 اجتيزت على نسخة من الإنتاج بـ MySQL 9.7.4 — الترتيب كاملًا نجح مرتين، و 04d3 يطابق بيانات الإنتاج.
**نُفِّذ على الإنتاج 2026-12-17 03:59–04:15 بنجاح كامل** — التفاصيل في `16_prod_migration_report.md`. لا تُعِد تشغيله.

**تحديث 2026-12-17 (الإصدار النهائي):** أُضيف 02d (ربط الموافقتين 8 و 24) و 09c (تكرارات رموز الأجهزة) بقرار المالك، وقيد اللوحات مؤجَّل.
الترتيب الكامل بهما نجح على استعادة جديدة من النسخة الاحتياطية (`fullrun-20261217-024524`: ALL_OK، وإعادة كل ملف آمنة).
المتبقي قبل الإنتاج: G1، G2، نسخة احتياطية جديدة **قبل التنفيذ مباشرة** (البيانات تغيّرت منذ اختبار النسخة)، وإعادة 02b precheck و 04b/04c على الإنتاج للتأكد أن الأعداد لم تتغير.

## 1) ما يجب أن يكون صحيحًا قبل أي تنفيذ

| # | البوابة | كيف تتحقق |
|---|---|---|
| G1 | معرفة كل تطبيق يكتب في القاعدة وإيقافه أثناء التنفيذ | مشروع Railway لا يحتوي إلا خدمة MySQL؛ حدّد أين يعمل الـ Backend الذي أنشأ البيانات |
| G2 | `JPA_DDL_AUTO=none` و `JPA_GENERATE_DDL=false` في متغيرات خدمة الـ Backend **قبل أول نشر** | لوحة Railway → Variables. القيم الافتراضية في `application.properties` هي `update` و `true` |
| G3 | نسخة احتياطية كاملة **ومُختبرة بالاستعادة** (القسم 3) | الاستعادة على نسخة منفصلة تنجح وأعداد الصفوف تطابق |
| G4 | تجربة كاملة (Rehearsal) للترتيب في القسم 2 على نسخة مستعادة تعمل بـ **MySQL 9.7** | كل الملفات تنتهي كما هو متوقع، وفحص 10 على النسخة يعطي قسم `precheck09` فارغًا |
| G5 | حفظ نتائج كل ملفات الفحص المسبق (قراءة فقط) من الإنتاج | القسم 2، الخطوة P |
| G6 | قرار 04d: نتائج 04b و 04c على **الإنتاج** تطابق المعرّفات والمبالغ المكتوبة في 04d2 و 04d3 | إن لم تطابق: تخطَّ 04d2 و 04d3 (04d1 إلزامي دائمًا) |

## 2) ترتيب التنفيذ النهائي

اتصال كل ملف (عدا المذكور تفاعليًا) بـ `mysql` يتوقف عند أول خطأ. **لا تستخدم `--force`**.

| الخطوة | الملف | النوع | ملاحظات |
|---|---|---|---|
| P | `00_precheck_readonly.sql`، `04_precheck_part_approval_readonly.sql`، `04b_*`، `04c_*`، `07_precheck_*`، `08_precheck_payment_methods_integrity.sql`، `02b_precheck_report_links_readonly.sql`، `09b_precheck_unique_keys_readonly.sql` | قراءة فقط | احفظ كل النتائج (يمكن تشغيلها بـ `tears_inspect`) |
| 1 | `01_receiving_images_index.sql` | DDL (فهرس) | الفهرس غير موجود على الإنتاج |
| 2 | `02_workflow_columns.sql` | DDL + ENUM→VARCHAR | pricing_status ×2، request_note.type |
| 3 | `02b_report_links_schema.sql` | DDL (**جديد**) | يجب قبل 04 وإلا فشل 04 عند فهرس `payment_intents(report_id)` |
| 4 | `02c_report_links_backfill.sql` | بيانات — **جلسة تفاعلية، COMMIT يدوي** | يربط 15 موافقة بقاعدة حتمية؛ المتوقع still_null = 10 قبل COMMIT |
| 4ب | `02d_link_approvals_8_24.sql` | بيانات — **جلسة تفاعلية، COMMIT يدوي** (معتمد 2026-12-17) | يربط الموافقة 8 بالتقرير 42 والموافقة 24 بالتقرير 64 فقط؛ المتوقع ok = 1 للسطرين ثم linked = 2، still_null = 8. الثماني الباقية تبقى NULL (`12_prodcopy_test_report.md` القسم 10) |
| 5 | `03_parts_pricing_reports.sql` | DDL | |
| 6 | `04_part_approval_payment.sql` | DDL | الخطوة 5ب تتخطى (القيد غير موجود على الإنتاج) |
| 7 | `04d1_legacy_mapping_schema.sql` | DDL | **إلزامي**: الكيان يحتاج `legacy_source` و `wallet_transaction_id` و `payment_intent_id NULL` |
| 8 | `04d2_legacy_mapping_backup.sql` ثم `04d3_legacy_mapping_data.sql` | بيانات — **مشروط بـ G6**، 04d3 تفاعلي بـ COMMIT يدوي | المعرّفات 7/75/124 تطابق بيانات الإنتاج (اختبار 2026-12-17)؛ أعد 04b/04c قبل التنفيذ للتأكد |
| 9 | `05_purchase_repair_invoices.sql` | DDL + ENUM→VARCHAR | |
| 10 | `06_invoice_integrity.sql` | DDL + Triggers | عميل يدعم `DELIMITER`؛ الانتهاء بـ `ERROR 1146 … tears06_DONE_*` = نجاح |
| 11 | `07_notifications_coupons.sql` | DDL + تحديث بيانات محدود | `UPDATE coupons` للقيم NULL فقط |
| 12 | `08_payment_methods_integrity.sql` | DDL + ENUM→VARCHAR | |
| 13 | `09a_enum_to_varchar_remaining.sql` | ENUM→VARCHAR (**جديد**) | 11 عمودًا لا تعالجها أي migration؛ يحذف أولًا قيد CHECK القديم `car_service_request_chk_1` (يُحفظ نصّه) |
| 13ب | `09c_dedupe_user_device_tokens.sql` | بيانات — **جلسة تفاعلية، COMMIT يدوي** (معتمد 2026-12-17) | يحذف 4 صفوف user_device مكررة (47، 54، 61، 74) بعد نسخها إلى `user_device_dedupe_backup_09c`، ويبقي الأحدث (48، 55، 62، 75). المتوقع: rows_deleted = 4، deleted_without_backup = 0، duplicated_tokens_left = 0، kept_is_newest = 1 |
| 14 | `09b_entity_unique_keys.sql` | قيود فريدة (**جديد**، أولوية منخفضة) | يضيف 5 قيود منها `uk_user_device_fcm_token`، و**يتخطى عمدًا** قيد `cars.plate_number_arabic` (9 لوحات مكررة؛ القيد مؤجَّل بقرار، لا حذف ولا دمج) دون أن يفشل |
| V | فحص 10 من جديد (`10_run_railway_inspection.ps1` بمستخدم `tears_inspect`) | قراءة فقط | المتوقع: قسم `precheck09` فارغ |
| D | نشر الـ Backend بالمتغيرين في G2 | — | |

### الملفات التي تحتاج COMMIT يدويًا (جلسة `mysql` تفاعلية واحدة لكل ملف: `source <الملف>` ← قارن المراجعة بالمتوقع ← `COMMIT;` أو `ROLLBACK;`)
| الملف | ما يغيّره | المتوقع قبل COMMIT (بيانات 2026-12-17) |
|---|---|---|
| `02c_report_links_backfill.sql` | `request_approval.report_id` لـ 15 موافقة | linked = 15، still_null = 10، wrong_request_links = 0 |
| `02d_link_approvals_8_24.sql` | `request_approval.report_id` للموافقتين 8 و 24 | ok = 1 للسطرين، linked = 2، still_null = 8، wrong_request_links = 0 |
| `04d3_legacy_mapping_data.sql` (مشروط بـ G6) | سجلات `payment_intent_part` القديمة للطلبات 7/75/124 | كما في مخرجات 04d3 على النسخة |
| `09c_dedupe_user_device_tokens.sql` | حذف 4 صفوف `user_device` بعد نسخها | rows_deleted = 4، deleted_without_backup = 0، duplicated_tokens_left = 0 |
إن خالف أي رقم المتوقع: `ROLLBACK;` وتوقّف (البيانات تغيّرت منذ الاختبار). بقية الملفات DDL تُطبَّق فورًا (لا معاملة)، وكلها آمنة للإعادة.

**لا تشغّل `06_invoice_integrity_verify.sql` على الإنتاج** (يُدرج صفوفًا اختبارية داخل معاملة ويقفل صفوفًا): شغّله في الـ Rehearsal فقط.

## 3) النسخ الاحتياطي والاستعادة

### ما يُنسخ
- القاعدة `railway` كاملة: البنية + البيانات + الـ triggers + الـ routines + الـ events.
- ملف بنية فقط (`--no-data`) للمقارنة السريعة بعد التنفيذ.
- إن كانت خدمة Railway تدعم Volume Backups: لقطة يدوية لـ `mysql-volume` قبل البدء (أسرع طريق للاستعادة الكاملة).

### أين يُحفظ
خارج مجلد المشروع وخارج OneDrive (النسخة تحتوي بيانات عملاء)، على قرص مشفّر. لا تُرفع إلى Git.

### الأمر (من داخل `railway shell --service MySQL` حتى تأتي بيانات الاتصال من متغيرات Railway)
ملاحظة 2026-12-17: النسخة المختبرة أُخذت بالمستخدم `tears_inspect` (SELECT فقط، يكفي لأن القاعدة بلا triggers / routines / events / views) وبجلسة READ ONLY، بدل `MYSQLUSER`. إن أُضيفت triggers (بعد 06) فالنسخ يحتاج صلاحية TRIGGER أيضًا. `mysqldump` 8.0.30 لا يقبل `--connect-timeout`.
يُفضّل عميل `mysqldump` من إصدار 9.x (مثل صورة Docker `mysql:9.7`) لأن الخادم 9.7.4؛ عميل 8.0 قد يعمل لكنه غير مضمون.

```powershell
$env:MYSQL_PWD = $env:MYSQLPASSWORD
mysqldump --no-defaults --host=$env:RAILWAY_TCP_PROXY_DOMAIN --port=$env:RAILWAY_TCP_PROXY_PORT --user=$env:MYSQLUSER --ssl-mode=REQUIRED --single-transaction --routines --triggers --events --hex-blob --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 --result-file=D:\TearsBackups\railway-before-migrations.sql railway
mysqldump --no-defaults --host=$env:RAILWAY_TCP_PROXY_DOMAIN --port=$env:RAILWAY_TCP_PROXY_PORT --user=$env:MYSQLUSER --ssl-mode=REQUIRED --no-data --routines --triggers --events --no-tablespaces --set-gtid-purged=OFF --result-file=D:\TearsBackups\railway-schema-before.sql railway
Remove-Item Env:MYSQL_PWD
```
(اسم القاعدة بلا `--databases` حتى يمكن استعادتها في قاعدة بأي اسم.)

### التحقق من النسخة
1. آخر سطر في الملف: `-- Dump completed`.
2. عدد `CREATE TABLE` = 56.
3. استعادتها في نسخة منفصلة (القسم التالي) ومطابقة عدد الصفوف لكل جدول مع الإنتاج.

### الاستعادة
- **التجربة (G3/G4)**: MySQL 9.7 محلي أو خدمة Railway منفصلة → `CREATE DATABASE railway_restore` → `mysql … railway_restore < railway-before-migrations.sql`.
- **استعادة الإنتاج عند فشل التنفيذ قبل النشر**: أوقف كل من يكتب، ثم إما استعادة لقطة الـ Volume من Railway، أو قاعدة جديدة فارغة تُستعاد فيها النسخة ثم يُوجَّه التطبيق إليها.
  الاستعادة فوق القاعدة نفسها لا تحذف الجداول التي أنشأتها الـ migrations (النسخة لا تعرفها)، لذا لا تُستخدم إلا بعد قرار صريح بإسقاط القاعدة وإعادة إنشائها.
- بعد نشر الكود الجديد وكتابته بيانات، الاستعادة تُفقد ما كُتب بعد النسخة؛ ملفات `*_rollback.sql` تتراجع عن البنية دون حذف بيانات (أوامرها الهدّامة معلّقة عمدًا).

## 4) ما بعد التنفيذ
- `JPA_DDL_AUTO=none` و `JPA_GENERATE_DDL=false` دائمًا على الإنتاج. لا تستخدم `validate`: الكيانات تصف أعمدة الحالات كـ `enum(...)` والـ migrations تحوّلها عمدًا إلى `VARCHAR(32)`، والمتوقع أن يرفضها التحقق (لم يُختبر).
- `02c`: الموافقات المتبقية `report_id = NULL` تُربط يدويًا، ثم اختياريًا `MODIFY report_id INT NOT NULL`.
- `09b`: أي قيد تخطّاه بسبب التكرار يُعالج بعد مراجعة البيانات ثم يُعاد تشغيل 09b.
