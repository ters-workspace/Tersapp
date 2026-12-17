-- =====================================================================
-- Tears – 02b: أعمدة report_id التي افترضت 02 و 04 أن Hibernate يضيفها (MySQL 8 / 9)
--
-- لماذا؟ فحص Railway (10) أظهر أن payment_intents.report_id و request_approval.report_id غير موجودين،
-- ولا تضيفهما أي migration: 02 (القسم د) تركهما لـ ddl-auto=update، و 04 تنشئ فهرسًا على
-- payment_intents(report_id) فتفشل بدون هذا الملف. على الإنتاج ddl-auto يجب أن يكون none، فلا بد منه.
--
-- يضيف (بنية فقط، لا يعدّل أي صف):
--   1) payment_intents.report_id INT NULL + فهرس idx_payment_intents_report (نفس اسم 04، فتتخطاه 04)
--      + مفتاح أجنبي إلى request_report(id). الكيان: @ManyToOne report_id يقبل NULL
--      (دفعات REQUEST القديمة تبقى NULL بلا backfill).
--   2) request_approval.report_id INT NULL + فريد uk_request_approval_report (report_id)
--      + مفتاح أجنبي إلى request_report(id). الكيان: nullable=false unique=true؛
--      يبقى NULL هنا حتى يربط 02c الموافقات القديمة، ثم NOT NULL اختياريًا (القسم الأخير في 02c).
--   3) request_approval: فهرس عادي idx_request_approval_request (request_id) ثم إزالة القيد الفريد
--      القديم على request_id وحده (أنشأه @OneToOne سابقًا؛ اسمه مولّد ويُقرأ من information_schema).
--      الكيان صار @ManyToOne: موافقة لكل نسخة تقرير. إزالة قيد لا تحذف أي صف.
--      الفهرس العادي يُنشأ أولًا لأن المفتاح الأجنبي على request_id يحتاج فهرسًا.
--
-- آمن للتكرار: كل خطوة مشروطة بفحص information_schema. لا DROP TABLE ولا DROP COLUMN ولا UPDATE/DELETE.
-- كل ALTER يُحفظ فورًا (DDL)؛ عند الفشل أصلح السبب وأعد تشغيل الملف كاملًا.
-- الترتيب: بعد 02 وقبل 03 و 04. الفحص المسبق: 02b_precheck_report_links_readonly.sql
-- التراجع: 02b_report_links_schema_rollback.sql
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- 1) payment_intents.report_id ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents' AND column_name = 'report_id') = 0,
    'ALTER TABLE `payment_intents` ADD COLUMN `report_id` INT NULL',
    'SELECT ''payment_intents.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
                  AND column_name = 'report_id' AND seq_in_index = 1) = 0,
    'CREATE INDEX idx_payment_intents_report ON `payment_intents` (report_id)',
    'SELECT ''index on payment_intents.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents'
                  AND column_name = 'report_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE `payment_intents` ADD CONSTRAINT fk_payment_intents_report FOREIGN KEY (report_id) REFERENCES `request_report` (id)',
    'SELECT ''FK on payment_intents.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2) request_approval.report_id ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_approval' AND column_name = 'report_id') = 0,
    'ALTER TABLE `request_approval` ADD COLUMN `report_id` INT NULL',
    'SELECT ''request_approval.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- فريد على report_id وحده (بأي اسم) – NULL مسموح بتكراره، فإضافته على عمود جديد كله NULL آمنة
SET @sql := IF((SELECT COUNT(*) FROM (
        SELECT index_name FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'request_approval' AND non_unique = 0
        GROUP BY index_name
        HAVING COUNT(*) = 1 AND MAX(column_name) = 'report_id') u) = 0,
    'ALTER TABLE `request_approval` ADD CONSTRAINT uk_request_approval_report UNIQUE (report_id)',
    'SELECT ''unique key on request_approval.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'request_approval'
                  AND column_name = 'report_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE `request_approval` ADD CONSTRAINT fk_request_approval_report FOREIGN KEY (report_id) REFERENCES `request_report` (id)',
    'SELECT ''FK on request_approval.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 3) request_approval: عدة موافقات للطلب (واحدة لكل تقرير) ----------
-- 3أ) فهرس عادي على request_id (يحتاجه المفتاح الأجنبي بعد إزالة القيد الفريد)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'request_approval'
                  AND index_name = 'idx_request_approval_request') = 0,
    'CREATE INDEX idx_request_approval_request ON `request_approval` (request_id)',
    'SELECT ''idx_request_approval_request exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3ب) إزالة القيد الفريد القديم على request_id وحده (اسمه مولّد، يُقرأ هنا) – لا يحذف أي صف.
--     يُنفَّذ فقط بعد وجود idx_request_approval_request.
SET @uk_request := (SELECT s.index_name FROM information_schema.statistics s
                    WHERE s.table_schema = DATABASE() AND s.table_name = 'request_approval'
                      AND s.non_unique = 0 AND s.index_name <> 'PRIMARY'
                    GROUP BY s.index_name
                    HAVING COUNT(*) = 1 AND MAX(s.column_name) = 'request_id'
                    LIMIT 1);
SET @has_plain := (SELECT COUNT(*) FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = 'request_approval'
                     AND index_name = 'idx_request_approval_request');
SET @sql := CASE
    WHEN @uk_request IS NULL THEN 'SELECT ''old unique key on request_approval.request_id not found – skipped'' AS info'
    WHEN @has_plain = 0 THEN 'SELECT ''idx_request_approval_request missing – old unique key NOT dropped'' AS warning'
    ELSE CONCAT('ALTER TABLE `request_approval` DROP INDEX `', @uk_request, '`') END;
SELECT @sql AS request_approval_old_unique_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- تحقق (قراءة فقط) ----------
SELECT table_name, column_name, column_type, is_nullable
FROM information_schema.columns
WHERE table_schema = DATABASE() AND column_name = 'report_id'
  AND table_name IN ('payment_intents', 'request_approval')
ORDER BY table_name;

-- المتوقع: request_approval = PRIMARY + uk_request_approval_report(report_id) + idx_request_approval_request(request_id)
--          + فهرس المفتاح الأجنبي على report_id إن أنشأه MySQL؛ ولا فريد على request_id وحده.
SELECT table_name, index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS cols
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name IN ('payment_intents', 'request_approval')
GROUP BY table_name, index_name, non_unique
ORDER BY table_name, index_name;

SELECT '02b done' AS info;
