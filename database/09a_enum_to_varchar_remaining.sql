-- =====================================================================
-- Tears – 09a: أعمدة ENUM المتبقية التي لا تقبل قيم الكود (MySQL 8 / 9) – ENUM → VARCHAR(32)
--
-- لماذا؟ فحص Railway (10) أظهر 28 عمود ENUM يرفض قيمًا من Java. 02 و 05 و 07 و 08 تعالج 17 منها.
-- هذه الأحد عشر لا تعالجها أي migration، فحفظ هذه القيم يفشل (STRICT_TRANS_TABLES):
--   PAYMENT_PENDING : car_service_request.customer_status, request_status_history.customer_status
--   REFUNDED        : car_service_request.payment_status, car_service_request.next_payment_status,
--                     payment_intents.initial_payment_status, payment_intents.next_payment_status,
--                     payment_intents.payment_status (+ EXPIRED), payment_invoice.status (+ EXPIRED)
--   ALL             : car_service_request.service_option, payment_intents.service_option, ticket.service_option
--
-- الأسلوب نفسه في 08:
--   * أمر ALTER واحد لكل جدول للأعمدة التي ما زالت ENUM فقط (إعادة بناء واحدة، ذري لكل جدول).
--   * يحافظ على CHARACTER SET و COLLATE و NULL/NOT NULL و DEFAULT (والافتراض الضمني لـ ENUM من نوع
--     NOT NULL) و COMMENT. القيم المخزنة تبقى حرفيًا (ENUM → VARCHAR ينسخ النص نفسه).
--   * التعريف الأصلي لكل عمود يُحفظ قبل التحويل في tears_migration_log (المفتاح 09a_enum:{table}.{column})
--     مرة واحدة فقط، ليعيده التراجع حرفيًا.
--   * تغيير النوع يعيد نسخ الجدول ويمنع الكتابة أثناءه: أوقف التطبيق أو نفّذه في وقت هادئ.
--
-- آمن للتكرار بعد أي فشل جزئي (أعد تشغيل الملف كاملًا). لا حذف أو تعديل صفوف في جداول المشروع؛ الـ DROP الوحيد
-- قيد CHECK رقمي قديم على هذه الأعمدة (انظر القسم قبل التحويل)، ويُحفظ نصّه أولًا.
-- الترتيب: بعد 08. التراجع: 09a_enum_to_varchar_remaining_rollback.sql
-- =====================================================================

SET NAMES utf8mb4;
SET SESSION group_concat_max_len = 16384;

CREATE TABLE IF NOT EXISTS `tears_migration_log` (
    migration    VARCHAR(64) NOT NULL,
    completed_at DATETIME    NOT NULL,
    note         VARCHAR(255) NULL,
    PRIMARY KEY (migration)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- التعريفات الأصلية (مرة واحدة؛ بدون IGNORE: تعريف أطول من 255 يوقف الملف قبل أي تحويل) ----------
INSERT INTO `tears_migration_log` (migration, completed_at, note)
SELECT CONCAT('09a_enum:', c.table_name, '.', c.column_name),
       UTC_TIMESTAMP(),
       CONCAT(c.column_type,
              ' CHARACTER SET ', c.character_set_name, ' COLLATE ', c.collation_name,
              IF(c.is_nullable = 'YES', ' NULL', ' NOT NULL'),
              IF(c.column_default IS NULL, '', CONCAT(' DEFAULT ', QUOTE(c.column_default))),
              IF(c.column_comment = '', '', CONCAT(' COMMENT ', QUOTE(c.column_comment))))
FROM information_schema.columns c
WHERE c.table_schema = DATABASE()
  AND c.data_type = 'enum'
  AND ((c.table_name = 'car_service_request'
        AND c.column_name IN ('customer_status', 'payment_status', 'next_payment_status', 'service_option'))
    OR (c.table_name = 'request_status_history' AND c.column_name = 'customer_status')
    OR (c.table_name = 'payment_intents'
        AND c.column_name IN ('initial_payment_status', 'next_payment_status', 'payment_status', 'service_option'))
    OR (c.table_name = 'payment_invoice' AND c.column_name = 'status')
    OR (c.table_name = 'ticket' AND c.column_name = 'service_option'))
  AND NOT EXISTS (SELECT 1 FROM `tears_migration_log` l
                  WHERE l.migration = CONCAT('09a_enum:', c.table_name, '.', c.column_name));

-- ---------- قيود CHECK قديمة من زمن ORDINAL (تُحذف قبل التحويل) ----------
-- على Railway يوجد car_service_request_chk_1 = (`payment_status` between 0 and 3): أنشأه Hibernate حين كان
-- العمود رقميًا (EnumType.ORDINAL). مع ENUM يقارن MySQL رقم الترتيب، فهو يمنع اليوم حفظ EXPIRED (4)
-- و FAILED (5)؛ ومع VARCHAR يقارن النص كرقم فيفشل التحويل نفسه (ERROR 3819 + 1292، ثبت في تجربة النسخة).
-- يُحذف فقط قيد CHECK على أحد الأعمدة الأحد عشر نصّه بالشكل الرقمي `(col between N and M)` تحديدًا،
-- بعد حفظ نصّه في tears_migration_log (المفتاح 09a_check:{table}.{constraint}). أي CHECK آخر لا يُلمس.
INSERT INTO `tears_migration_log` (migration, completed_at, note)
SELECT CONCAT('09a_check:', tc.table_name, '.', cc.constraint_name), UTC_TIMESTAMP(), cc.check_clause
FROM information_schema.check_constraints cc
JOIN information_schema.table_constraints tc
  ON tc.constraint_schema = cc.constraint_schema AND tc.constraint_name = cc.constraint_name
 AND tc.constraint_type = 'CHECK'
WHERE cc.constraint_schema = DATABASE()
  AND REGEXP_LIKE(cc.check_clause, '^[(]`[a-z_]+` between -?[0-9]+ and -?[0-9]+[)]$', 'c')
  AND CONCAT(tc.table_name, '.', SUBSTRING_INDEX(SUBSTRING_INDEX(cc.check_clause, '`', 2), '`', -1)) IN (
      'car_service_request.customer_status', 'car_service_request.payment_status',
      'car_service_request.next_payment_status', 'car_service_request.service_option',
      'request_status_history.customer_status',
      'payment_intents.initial_payment_status', 'payment_intents.next_payment_status',
      'payment_intents.payment_status', 'payment_intents.service_option',
      'payment_invoice.status', 'ticket.service_option')
  AND NOT EXISTS (SELECT 1 FROM `tears_migration_log` l
                  WHERE l.migration = CONCAT('09a_check:', tc.table_name, '.', cc.constraint_name));

SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''car_service_request: no legacy ordinal CHECK – skipped'' AS info',
    CONCAT('ALTER TABLE `car_service_request` ', GROUP_CONCAT(CONCAT('DROP CHECK `', tc.constraint_name, '`') SEPARATOR ', ')))
    FROM information_schema.table_constraints tc
    JOIN `tears_migration_log` l ON l.migration = CONCAT('09a_check:', tc.table_name, '.', tc.constraint_name)
    WHERE tc.constraint_schema = DATABASE() AND tc.table_name = 'car_service_request' AND tc.constraint_type = 'CHECK');
SELECT @sql AS car_service_request_check_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''request_status_history: no legacy ordinal CHECK – skipped'' AS info',
    CONCAT('ALTER TABLE `request_status_history` ', GROUP_CONCAT(CONCAT('DROP CHECK `', tc.constraint_name, '`') SEPARATOR ', ')))
    FROM information_schema.table_constraints tc
    JOIN `tears_migration_log` l ON l.migration = CONCAT('09a_check:', tc.table_name, '.', tc.constraint_name)
    WHERE tc.constraint_schema = DATABASE() AND tc.table_name = 'request_status_history' AND tc.constraint_type = 'CHECK');
SELECT @sql AS request_status_history_check_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''payment_intents: no legacy ordinal CHECK – skipped'' AS info',
    CONCAT('ALTER TABLE `payment_intents` ', GROUP_CONCAT(CONCAT('DROP CHECK `', tc.constraint_name, '`') SEPARATOR ', ')))
    FROM information_schema.table_constraints tc
    JOIN `tears_migration_log` l ON l.migration = CONCAT('09a_check:', tc.table_name, '.', tc.constraint_name)
    WHERE tc.constraint_schema = DATABASE() AND tc.table_name = 'payment_intents' AND tc.constraint_type = 'CHECK');
SELECT @sql AS payment_intents_check_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''payment_invoice: no legacy ordinal CHECK – skipped'' AS info',
    CONCAT('ALTER TABLE `payment_invoice` ', GROUP_CONCAT(CONCAT('DROP CHECK `', tc.constraint_name, '`') SEPARATOR ', ')))
    FROM information_schema.table_constraints tc
    JOIN `tears_migration_log` l ON l.migration = CONCAT('09a_check:', tc.table_name, '.', tc.constraint_name)
    WHERE tc.constraint_schema = DATABASE() AND tc.table_name = 'payment_invoice' AND tc.constraint_type = 'CHECK');
SELECT @sql AS payment_invoice_check_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''ticket: no legacy ordinal CHECK – skipped'' AS info',
    CONCAT('ALTER TABLE `ticket` ', GROUP_CONCAT(CONCAT('DROP CHECK `', tc.constraint_name, '`') SEPARATOR ', ')))
    FROM information_schema.table_constraints tc
    JOIN `tears_migration_log` l ON l.migration = CONCAT('09a_check:', tc.table_name, '.', tc.constraint_name)
    WHERE tc.constraint_schema = DATABASE() AND tc.table_name = 'ticket' AND tc.constraint_type = 'CHECK');
SELECT @sql AS ticket_check_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- ENUM → VARCHAR(32): أمر واحد لكل جدول ----------
-- car_service_request
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''car_service_request: no remaining ENUM columns – skipped'' AS info',
    CONCAT('ALTER TABLE `car_service_request` ', GROUP_CONCAT(
        CONCAT('MODIFY `', column_name, '` VARCHAR(32)',
               ' CHARACTER SET ', character_set_name, ' COLLATE ', collation_name,
               IF(is_nullable = 'YES', ' NULL', ' NOT NULL'),
               CASE
                   WHEN column_default IS NOT NULL THEN CONCAT(' DEFAULT ', QUOTE(column_default))
                   WHEN is_nullable = 'NO'
                       THEN CONCAT(' DEFAULT ', QUOTE(SUBSTRING_INDEX(SUBSTRING_INDEX(column_type, '''', 2), '''', -1)))
                   ELSE ''
               END,
               IF(column_comment = '', '', CONCAT(' COMMENT ', QUOTE(column_comment))))
        ORDER BY ordinal_position SEPARATOR ', ')))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'car_service_request' AND data_type = 'enum'
      AND column_name IN ('customer_status', 'payment_status', 'next_payment_status', 'service_option'));
SELECT @sql AS car_service_request_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- request_status_history
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''request_status_history: no remaining ENUM columns – skipped'' AS info',
    CONCAT('ALTER TABLE `request_status_history` ', GROUP_CONCAT(
        CONCAT('MODIFY `', column_name, '` VARCHAR(32)',
               ' CHARACTER SET ', character_set_name, ' COLLATE ', collation_name,
               IF(is_nullable = 'YES', ' NULL', ' NOT NULL'),
               CASE
                   WHEN column_default IS NOT NULL THEN CONCAT(' DEFAULT ', QUOTE(column_default))
                   WHEN is_nullable = 'NO'
                       THEN CONCAT(' DEFAULT ', QUOTE(SUBSTRING_INDEX(SUBSTRING_INDEX(column_type, '''', 2), '''', -1)))
                   ELSE ''
               END,
               IF(column_comment = '', '', CONCAT(' COMMENT ', QUOTE(column_comment))))
        ORDER BY ordinal_position SEPARATOR ', ')))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_status_history' AND data_type = 'enum'
      AND column_name = 'customer_status');
SELECT @sql AS request_status_history_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- payment_intents
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''payment_intents: no remaining ENUM columns – skipped'' AS info',
    CONCAT('ALTER TABLE `payment_intents` ', GROUP_CONCAT(
        CONCAT('MODIFY `', column_name, '` VARCHAR(32)',
               ' CHARACTER SET ', character_set_name, ' COLLATE ', collation_name,
               IF(is_nullable = 'YES', ' NULL', ' NOT NULL'),
               CASE
                   WHEN column_default IS NOT NULL THEN CONCAT(' DEFAULT ', QUOTE(column_default))
                   WHEN is_nullable = 'NO'
                       THEN CONCAT(' DEFAULT ', QUOTE(SUBSTRING_INDEX(SUBSTRING_INDEX(column_type, '''', 2), '''', -1)))
                   ELSE ''
               END,
               IF(column_comment = '', '', CONCAT(' COMMENT ', QUOTE(column_comment))))
        ORDER BY ordinal_position SEPARATOR ', ')))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'payment_intents' AND data_type = 'enum'
      AND column_name IN ('initial_payment_status', 'next_payment_status', 'payment_status', 'service_option'));
SELECT @sql AS payment_intents_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- payment_invoice
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''payment_invoice: no remaining ENUM columns – skipped'' AS info',
    CONCAT('ALTER TABLE `payment_invoice` ', GROUP_CONCAT(
        CONCAT('MODIFY `', column_name, '` VARCHAR(32)',
               ' CHARACTER SET ', character_set_name, ' COLLATE ', collation_name,
               IF(is_nullable = 'YES', ' NULL', ' NOT NULL'),
               CASE
                   WHEN column_default IS NOT NULL THEN CONCAT(' DEFAULT ', QUOTE(column_default))
                   WHEN is_nullable = 'NO'
                       THEN CONCAT(' DEFAULT ', QUOTE(SUBSTRING_INDEX(SUBSTRING_INDEX(column_type, '''', 2), '''', -1)))
                   ELSE ''
               END,
               IF(column_comment = '', '', CONCAT(' COMMENT ', QUOTE(column_comment))))
        ORDER BY ordinal_position SEPARATOR ', ')))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'payment_invoice' AND data_type = 'enum'
      AND column_name = 'status');
SELECT @sql AS payment_invoice_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ticket
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''ticket: no remaining ENUM columns – skipped'' AS info',
    CONCAT('ALTER TABLE `ticket` ', GROUP_CONCAT(
        CONCAT('MODIFY `', column_name, '` VARCHAR(32)',
               ' CHARACTER SET ', character_set_name, ' COLLATE ', collation_name,
               IF(is_nullable = 'YES', ' NULL', ' NOT NULL'),
               CASE
                   WHEN column_default IS NOT NULL THEN CONCAT(' DEFAULT ', QUOTE(column_default))
                   WHEN is_nullable = 'NO'
                       THEN CONCAT(' DEFAULT ', QUOTE(SUBSTRING_INDEX(SUBSTRING_INDEX(column_type, '''', 2), '''', -1)))
                   ELSE ''
               END,
               IF(column_comment = '', '', CONCAT(' COMMENT ', QUOTE(column_comment))))
        ORDER BY ordinal_position SEPARATOR ', ')))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'ticket' AND data_type = 'enum'
      AND column_name = 'service_option');
SELECT @sql AS ticket_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =====================================================================
-- Postcheck
-- =====================================================================
-- 1) المتوقع 11 صفًا كلها OK
SELECT table_name, column_name, column_type, is_nullable, column_default, collation_name,
       IF(data_type = 'varchar' AND character_maximum_length = 32, 'OK', 'NOT CONVERTED') AS result
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'car_service_request'
        AND column_name IN ('customer_status', 'payment_status', 'next_payment_status', 'service_option'))
    OR (table_name = 'request_status_history' AND column_name = 'customer_status')
    OR (table_name = 'payment_intents'
        AND column_name IN ('initial_payment_status', 'next_payment_status', 'payment_status', 'service_option'))
    OR (table_name = 'payment_invoice' AND column_name = 'status')
    OR (table_name = 'ticket' AND column_name = 'service_option'))
ORDER BY table_name, column_name;

-- 2) التعريفات الأصلية المحفوظة للتراجع (المتوقع 11 صفًا)
SELECT migration, note FROM `tears_migration_log` WHERE migration LIKE '09a\_enum:%' ORDER BY migration;

-- 2ب) قيود CHECK الرقمية القديمة المحذوفة (نصّها محفوظ للتراجع) وما بقي من CHECK على الجداول الخمسة (المتوقع لا شيء)
SELECT migration, note AS dropped_check_clause FROM `tears_migration_log` WHERE migration LIKE '09a\_check:%' ORDER BY migration;
SELECT tc.table_name, tc.constraint_name, cc.check_clause AS remaining_check
FROM information_schema.table_constraints tc
JOIN information_schema.check_constraints cc
  ON cc.constraint_schema = tc.constraint_schema AND cc.constraint_name = tc.constraint_name
WHERE tc.constraint_schema = DATABASE() AND tc.constraint_type = 'CHECK'
  AND tc.table_name IN ('car_service_request', 'request_status_history', 'payment_intents', 'payment_invoice', 'ticket');

-- 3) عدد الصفوف (يجب ألا يتغير؛ قارنه بما قبل التنفيذ)
SELECT 'car_service_request' AS table_name, COUNT(*) AS rows_count FROM car_service_request
UNION ALL SELECT 'request_status_history', COUNT(*) FROM request_status_history
UNION ALL SELECT 'payment_intents', COUNT(*) FROM payment_intents
UNION ALL SELECT 'payment_invoice', COUNT(*) FROM payment_invoice
UNION ALL SELECT 'ticket', COUNT(*) FROM ticket;

SELECT '09a done' AS info;
