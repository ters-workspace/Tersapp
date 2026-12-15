-- =====================================================================
-- Tears – 02: أعمدة وأنواع تحتاجها تعديلات دورة Tears الموجودة في الكود حاليًا
-- (ليست من إصلاح الاستلام نفسه؛ مصدرها كيانات/Enums معدّلة وغير مرفوعة في Git)
--
-- لماذا؟ application.properties يستخدم ddl-auto=update، وهو:
--   * يضيف الأعمدة الناقصة تلقائيًا عند التشغيل،
--   * لكنه لا يعدّل أعمدة ENUM الموجودة، فإدخال قيمة جديدة مثل
--     PricingStatus.PURCHASING / DUNE أو RequestNoteType.ADMIN يفشل بخطأ "Data truncated".
--
-- كل خطوة مشروطة بفحص information_schema: آمن للتكرار، إضافي فقط،
-- لا DROP ولا TRUNCATE ولا حذف بيانات. تحويل ENUM -> VARCHAR يحافظ على القيم كما هي.
-- شغّل 00_precheck_readonly.sql أولًا. التراجع: 02_workflow_columns_rollback.sql
-- =====================================================================

-- ---------- (أ) request_status_history: أعمدة جديدة ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
                  AND column_name = 'previous_staff_status') = 0,
    'ALTER TABLE request_status_history ADD COLUMN previous_staff_status VARCHAR(32) NULL',
    'SELECT ''previous_staff_status exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
                  AND column_name = 'changed_by_role') = 0,
    'ALTER TABLE request_status_history ADD COLUMN changed_by_role VARCHAR(32) NULL',
    'SELECT ''changed_by_role exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
                  AND column_name = 'change_reason') = 0,
    'ALTER TABLE request_status_history ADD COLUMN change_reason TEXT NULL',
    'SELECT ''change_reason exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- (ب) car_service_request: أعمدة جديدة ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'car_service_request'
                  AND column_name = 'general_note') = 0,
    'ALTER TABLE car_service_request ADD COLUMN general_note VARCHAR(250) NULL',
    'SELECT ''general_note exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- عمود المفتاح فقط؛ قيد المفتاح الأجنبي يضيفه Hibernate (ddl-auto=update) باسمه المولّد
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'car_service_request'
                  AND column_name = 'selected_pricing_id') = 0,
    'ALTER TABLE car_service_request ADD COLUMN selected_pricing_id INT NULL',
    'SELECT ''selected_pricing_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- (ج) تحويل أعمدة ENUM القديمة إلى VARCHAR(32) ----------
-- يُنفّذ فقط إذا كان العمود ENUM ولا يحتوي القيم الجديدة. يحافظ على NULL/NOT NULL الحالي.

-- car_service_request.pricing_status  (NEW, PRICING, PRICED -> + PURCHASING, DUNE)
SET @sql := (SELECT IF(COUNT(*) = 1,
    CONCAT('ALTER TABLE car_service_request MODIFY pricing_status VARCHAR(32) ',
           IF(MAX(is_nullable) = 'YES', 'NULL', 'NOT NULL')),
    'SELECT ''car_service_request.pricing_status not an old ENUM – skipped'' AS info')
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'car_service_request'
      AND column_name = 'pricing_status' AND data_type = 'enum'
      AND column_type NOT LIKE '%''PURCHASING''%');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_status_history.pricing_status
SET @sql := (SELECT IF(COUNT(*) = 1,
    CONCAT('ALTER TABLE request_status_history MODIFY pricing_status VARCHAR(32) ',
           IF(MAX(is_nullable) = 'YES', 'NULL', 'NOT NULL')),
    'SELECT ''request_status_history.pricing_status not an old ENUM – skipped'' AS info')
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
      AND column_name = 'pricing_status' AND data_type = 'enum'
      AND column_type NOT LIKE '%''PURCHASING''%');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_note.type  (CUSTOMER, EMPLOYEE -> + ADMIN)
SET @sql := (SELECT IF(COUNT(*) = 1,
    CONCAT('ALTER TABLE request_note MODIFY `type` VARCHAR(32) ',
           IF(MAX(is_nullable) = 'YES', 'NULL', 'NOT NULL')),
    'SELECT ''request_note.type not an old ENUM – skipped'' AS info')
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_note'
      AND column_name = 'type' AND data_type = 'enum'
      AND column_type NOT LIKE '%''ADMIN''%');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- (د) غير مشمول هنا عمدًا – يحتاج مراجعة بياناتك أولًا ----------
-- request_approval: الكيان أصبح ManyToOne على request_id + report_id NOT NULL UNIQUE.
--   يتطلب: ربط كل موافقة قديمة بتقرير (backfill)، ثم إزالة القيد الفريد القديم على request_id
--   الذي أنشأه @OneToOne. هذا يعتمد على البيانات الفعلية؛ أرسل ناتج الاستعلامين 1 و 2 من 00.
-- payment_intents: عمود report_id جديد + قيد فريد (report_id, type). عمود NULL يضيفه
--   Hibernate تلقائيًا؛ القيد الفريد آمن طالما لا توجد صفوف مكررة (report_id, type) غير NULL.
