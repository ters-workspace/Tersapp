-- =====================================================================
-- Tears – 05: الشراء وفواتير الشراء والإصلاح ودورات الفحص/الإصلاح وربط التذاكر
--
-- يضيف:
--   1) تحويل أعمدة حالة الطلب وتصنيف التذكرة من ENUM (إن كانت ENUM) إلى VARCHAR(32)
--      حتى تقبل القيم الجديدة: حالة الطلب PURCHASING وتصنيفات التذاكر الجديدة.
--      القيم المخزنة لا تتغير (التحويل من ENUM إلى VARCHAR يحفظ النص نفسه).
--   2) جدول inspection_cycle  : دورات الفحص (الأولى + كل رجوع من «قيد الاختبار»)
--   3) جدول purchase_task     : مهمة الشراء لكل تقرير معتمد (واحدة لكل تقرير)
--   4) جدول repair_cycle      : دورات الإصلاح (كل دخول إلى «جاري الإصلاح»)
--   5) جدول request_invoice   : فواتير الشراء والإصلاح (الملف خارج /uploads العام)
--   6) pricing_cycle.inspection_cycle_id (NULL للدورات السابقة)
--   7) ticket.report_id / ticket.part_id (NULL للتذاكر السابقة)
--
-- إضافي فقط: لا DROP ولا TRUNCATE ولا UPDATE/DELETE لبيانات موجودة.
-- آمن للتكرار: كل خطوة مشروطة بفحص information_schema أو IF NOT EXISTS.
-- مهم: طبّقه قبل نشر الكود الجديد. لو بقي staff_status من نوع ENUM فإن كتابة PURCHASING
-- ستفشل (أو تُخزَّن فارغة إن لم يكن sql_mode صارمًا).
-- التراجع: 05_purchase_repair_invoices_rollback.sql
--
-- قبل التطبيق: تأكد أن id في car_service_request و employee و request_report و request_part
-- و pricing_cycle من نوع INT (هكذا ينشئها Hibernate لحقول Integer، وكذلك 03).
-- ملاحظة: كل ALTER/CREATE هنا DDL يُنفّذ commit ضمنيًا؛ لا يوجد تعديل بيانات يحتاج معاملة.
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- 1) ENUM → VARCHAR(32) مع الحفاظ على NULL/NOT NULL والقيمة الافتراضية ----------
-- car_service_request.staff_status
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''car_service_request.staff_status is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE car_service_request MODIFY staff_status VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'car_service_request'
      AND column_name = 'staff_status' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_status_history.staff_status
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''request_status_history.staff_status is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE request_status_history MODIFY staff_status VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
      AND column_name = 'staff_status' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_status_history.previous_staff_status (أُنشئ VARCHAR في 02؛ للاحتياط فقط)
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''request_status_history.previous_staff_status is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE request_status_history MODIFY previous_staff_status VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
      AND column_name = 'previous_staff_status' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_note.request_status
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''request_note.request_status is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE request_note MODIFY request_status VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_note'
      AND column_name = 'request_status' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_image.uploaded_at_status
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''request_image.uploaded_at_status is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE request_image MODIFY uploaded_at_status VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_image'
      AND column_name = 'uploaded_at_status' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_part_change.request_status (أُنشئ VARCHAR في 03؛ للاحتياط فقط)
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''request_part_change.request_status is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE request_part_change MODIFY request_status VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_part_change'
      AND column_name = 'request_status' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ticket.problem_type (تصنيفات التذاكر الجديدة؛ القديمة تبقى كما هي)
SET @sql := (SELECT IF(COUNT(*) = 0,
        'SELECT ''ticket.problem_type is not ENUM – skipped'' AS info',
        CONCAT('ALTER TABLE ticket MODIFY problem_type VARCHAR(32) ',
               IF(MAX(is_nullable) = 'NO', 'NOT NULL', 'NULL'),
               IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default))))))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'ticket'
      AND column_name = 'problem_type' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2) inspection_cycle ----------
CREATE TABLE IF NOT EXISTS inspection_cycle (
    id                     INT          NOT NULL AUTO_INCREMENT,
    request_id             INT          NOT NULL,
    cycle_number           INT          NOT NULL,
    trigger_reason         VARCHAR(32)  NOT NULL,
    started_by_employee_id INT          NULL,
    started_at             DATETIME(6)  NULL,
    ended_at               DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_inspection_cycle_request_number UNIQUE (request_id, cycle_number),
    CONSTRAINT fk_inspection_cycle_request  FOREIGN KEY (request_id)             REFERENCES car_service_request (id),
    CONSTRAINT fk_inspection_cycle_employee FOREIGN KEY (started_by_employee_id) REFERENCES employee (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 3) purchase_task ----------
CREATE TABLE IF NOT EXISTS purchase_task (
    id                       INT           NOT NULL AUTO_INCREMENT,
    request_id               INT           NOT NULL,
    report_id                INT           NOT NULL,
    pricing_cycle_id         INT           NULL,
    technician_id            INT           NULL,
    pricing_employee_id      INT           NULL,
    sent_at                  DATETIME(6)   NULL,
    completed_at             DATETIME(6)   NULL,
    completed_by_employee_id INT           NULL,
    note                     VARCHAR(500)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_purchase_task_report UNIQUE (report_id),
    KEY idx_purchase_task_request (request_id, sent_at),
    CONSTRAINT fk_purchase_task_request          FOREIGN KEY (request_id)               REFERENCES car_service_request (id),
    CONSTRAINT fk_purchase_task_report           FOREIGN KEY (report_id)                REFERENCES request_report (id),
    CONSTRAINT fk_purchase_task_pricing_cycle    FOREIGN KEY (pricing_cycle_id)         REFERENCES pricing_cycle (id),
    CONSTRAINT fk_purchase_task_technician       FOREIGN KEY (technician_id)            REFERENCES employee (id),
    CONSTRAINT fk_purchase_task_pricing_employee FOREIGN KEY (pricing_employee_id)      REFERENCES employee (id),
    CONSTRAINT fk_purchase_task_completed_by     FOREIGN KEY (completed_by_employee_id) REFERENCES employee (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 4) repair_cycle ----------
CREATE TABLE IF NOT EXISTS repair_cycle (
    id               INT          NOT NULL AUTO_INCREMENT,
    request_id       INT          NOT NULL,
    cycle_number     INT          NOT NULL,
    report_id        INT          NULL,
    purchase_task_id INT          NULL,
    technician_id    INT          NULL,
    started_at       DATETIME(6)  NULL,
    ended_at         DATETIME(6)  NULL,
    end_reason       VARCHAR(32)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_repair_cycle_request_number UNIQUE (request_id, cycle_number),
    CONSTRAINT fk_repair_cycle_request       FOREIGN KEY (request_id)       REFERENCES car_service_request (id),
    CONSTRAINT fk_repair_cycle_report        FOREIGN KEY (report_id)        REFERENCES request_report (id),
    CONSTRAINT fk_repair_cycle_purchase_task FOREIGN KEY (purchase_task_id) REFERENCES purchase_task (id),
    CONSTRAINT fk_repair_cycle_technician    FOREIGN KEY (technician_id)    REFERENCES employee (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 5) request_invoice ----------
CREATE TABLE IF NOT EXISTS request_invoice (
    id                      INT           NOT NULL AUTO_INCREMENT,
    request_id              INT           NOT NULL,
    invoice_type            VARCHAR(16)   NOT NULL,
    purchase_task_id        INT           NULL,
    repair_cycle_id         INT           NULL,
    report_id               INT           NULL,
    uploaded_by_employee_id INT           NOT NULL,
    storage_key             VARCHAR(255)  NOT NULL,
    original_name           VARCHAR(255)  NULL,
    content_type            VARCHAR(100)  NULL,
    size_bytes              BIGINT        NULL,
    content_sha256          VARCHAR(64)   NOT NULL,
    note                    VARCHAR(500)  NULL,
    uploaded_at             DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_invoice_purchase_hash UNIQUE (purchase_task_id, content_sha256),
    CONSTRAINT uk_invoice_repair_hash   UNIQUE (repair_cycle_id, content_sha256),
    KEY idx_invoice_request (request_id, uploaded_at),
    CONSTRAINT fk_invoice_request       FOREIGN KEY (request_id)              REFERENCES car_service_request (id),
    CONSTRAINT fk_invoice_purchase_task FOREIGN KEY (purchase_task_id)        REFERENCES purchase_task (id),
    CONSTRAINT fk_invoice_repair_cycle  FOREIGN KEY (repair_cycle_id)         REFERENCES repair_cycle (id),
    CONSTRAINT fk_invoice_report        FOREIGN KEY (report_id)               REFERENCES request_report (id),
    CONSTRAINT fk_invoice_uploaded_by   FOREIGN KEY (uploaded_by_employee_id) REFERENCES employee (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- 6) pricing_cycle.inspection_cycle_id ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'pricing_cycle'
                  AND column_name = 'inspection_cycle_id') = 0,
    'ALTER TABLE pricing_cycle ADD COLUMN inspection_cycle_id INT NULL',
    'SELECT ''pricing_cycle.inspection_cycle_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'pricing_cycle'
                  AND column_name = 'inspection_cycle_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE pricing_cycle ADD CONSTRAINT fk_pricing_cycle_inspection_cycle FOREIGN KEY (inspection_cycle_id) REFERENCES inspection_cycle (id)',
    'SELECT ''FK on pricing_cycle.inspection_cycle_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 7) ticket.report_id / ticket.part_id ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'ticket'
                  AND column_name = 'report_id') = 0,
    'ALTER TABLE ticket ADD COLUMN report_id INT NULL',
    'SELECT ''ticket.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'ticket'
                  AND column_name = 'part_id') = 0,
    'ALTER TABLE ticket ADD COLUMN part_id INT NULL',
    'SELECT ''ticket.part_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'ticket'
                  AND column_name = 'report_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE ticket ADD CONSTRAINT fk_ticket_report FOREIGN KEY (report_id) REFERENCES request_report (id)',
    'SELECT ''FK on ticket.report_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'ticket'
                  AND column_name = 'part_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE ticket ADD CONSTRAINT fk_ticket_part FOREIGN KEY (part_id) REFERENCES request_part (id)',
    'SELECT ''FK on ticket.part_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- تحقق (قراءة فقط) ----------
SELECT table_name, column_name, data_type, column_type, is_nullable
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'car_service_request'   AND column_name = 'staff_status')
    OR (table_name = 'request_status_history' AND column_name IN ('staff_status', 'previous_staff_status'))
    OR (table_name = 'request_note'           AND column_name = 'request_status')
    OR (table_name = 'request_image'          AND column_name = 'uploaded_at_status')
    OR (table_name = 'request_part_change'    AND column_name = 'request_status')
    OR (table_name = 'ticket'                 AND column_name IN ('problem_type', 'report_id', 'part_id'))
    OR (table_name = 'pricing_cycle'          AND column_name = 'inspection_cycle_id'))
ORDER BY table_name, column_name;

SELECT table_name FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name IN ('inspection_cycle', 'purchase_task', 'repair_cycle', 'request_invoice');

-- القيم الحالية لم تتغير (للمقارنة قبل/بعد)
SELECT staff_status, COUNT(*) FROM car_service_request GROUP BY staff_status;
SELECT problem_type, COUNT(*) FROM ticket GROUP BY problem_type;
