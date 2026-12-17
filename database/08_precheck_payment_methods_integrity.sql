-- =====================================================================
-- Tears – 08 pre-check (قراءة فقط): لا يغيّر شيئًا. شغّله قبل 08_payment_methods_integrity.sql واحفظ نتيجته.
-- كل استعلام على جدول مشروع يعمل فقط إن كان الجدول موجودًا؛ الفحص لا يتوقف إن كان أحدها مفقودًا.
-- =====================================================================

SET NAMES utf8mb4;

-- 0) الجداول: موجودة؟ المحرك وصيغة الصفوف (القيد الفريد على reference_number VARCHAR(255) utf8mb4 = 1020 بايت
--    يحتاج ROW_FORMAT=DYNAMIC أو COMPRESSED مع innodb_large_prefix=ON؛ COMPACT/REDUNDANT = يفشل الإنشاء بخطأ 1071)
SELECT t.name AS table_name,
       IF(i.table_name IS NULL, 'MISSING', 'EXISTS') AS state,
       i.engine, i.row_format, i.table_collation
FROM (SELECT 'car_service_request' AS name UNION ALL SELECT 'payment_intents'
      UNION ALL SELECT 'wallet_transaction' UNION ALL SELECT 'tears_migration_log') t
LEFT JOIN information_schema.tables i
       ON i.table_schema = DATABASE() AND i.table_name = t.name
ORDER BY t.name;

-- innodb_large_prefix و innodb_file_format أُزيلا في MySQL 8.0 (قراءتهما تفشل بخطأ 1193 على 8/9): تُعرض عبر SHOW VARIABLES فقط إن وُجدا
SELECT @@version AS mysql_version, @@sql_mode AS sql_mode, @@innodb_default_row_format AS innodb_default_row_format;
SHOW VARIABLES WHERE Variable_name IN ('innodb_large_prefix', 'innodb_file_format');

-- 1) عدد الصفوف (للمقارنة مع Postcheck)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'car_service_request') > 0,
    'SELECT ''car_service_request'' AS table_name, COUNT(*) AS rows_count FROM car_service_request',
    'SELECT ''car_service_request MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents') > 0,
    'SELECT ''payment_intents'' AS table_name, COUNT(*) AS rows_count FROM payment_intents',
    'SELECT ''payment_intents MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction') > 0,
    'SELECT ''wallet_transaction'' AS table_name, COUNT(*) AS rows_count FROM wallet_transaction',
    'SELECT ''wallet_transaction MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) أعمدة الدفع السبعة: التعريف الكامل (يُحفظ كما هو للتراجع؛ ترتيب قيم ENUM قد يختلف بين الأعمدة)
--    MISSING = العمود غير موجود (أو جدوله)؛ المتوقع: كلها enum
SELECT w.table_name, w.column_name,
       IF(c.column_name IS NULL, 'MISSING', c.data_type) AS data_type,
       c.column_type, c.is_nullable, c.column_default, c.column_comment, c.extra,
       c.character_set_name, c.collation_name,
       CHAR_LENGTH(CONCAT(c.column_type, ' CHARACTER SET ', c.character_set_name, ' COLLATE ', c.collation_name,
                          ' NOT NULL', IFNULL(CONCAT(' DEFAULT ', QUOTE(c.column_default)), ''),
                          IF(c.column_comment = '', '', CONCAT(' COMMENT ', QUOTE(c.column_comment))))) AS saved_definition_length
FROM (SELECT 'car_service_request' AS table_name, 'payment_method' AS column_name
      UNION ALL SELECT 'car_service_request', 'initial_payment_method'
      UNION ALL SELECT 'car_service_request', 'next_payment_method'
      UNION ALL SELECT 'payment_intents', 'payment_method'
      UNION ALL SELECT 'payment_intents', 'initial_payment_method'
      UNION ALL SELECT 'payment_intents', 'next_payment_method'
      UNION ALL SELECT 'wallet_transaction', 'payment_method') w
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = w.table_name AND c.column_name = w.column_name
ORDER BY w.table_name, w.column_name;
-- saved_definition_length يجب أن يكون أقل من 255 (حد حفظ التعريف في tears_migration_log)

-- 3) توزيع القيم الحالية في كل عمود (يُقارن بقسم 3 في Postcheck: لا قيم مفقودة ولا جديدة)
--    وقيمة فارغة '' = قيمة ENUM غير صالحة محفوظة سابقًا (تبقى '' بعد التحويل)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'car_service_request') > 0,
    'SELECT ''car_service_request.payment_method'' AS column_name, payment_method AS value, COUNT(*) AS rows_count FROM car_service_request GROUP BY payment_method
     UNION ALL SELECT ''car_service_request.initial_payment_method'', initial_payment_method, COUNT(*) FROM car_service_request GROUP BY initial_payment_method
     UNION ALL SELECT ''car_service_request.next_payment_method'', next_payment_method, COUNT(*) FROM car_service_request GROUP BY next_payment_method',
    'SELECT ''car_service_request MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'payment_intents') > 0,
    'SELECT ''payment_intents.payment_method'' AS column_name, payment_method AS value, COUNT(*) AS rows_count FROM payment_intents GROUP BY payment_method
     UNION ALL SELECT ''payment_intents.initial_payment_method'', initial_payment_method, COUNT(*) FROM payment_intents GROUP BY initial_payment_method
     UNION ALL SELECT ''payment_intents.next_payment_method'', next_payment_method, COUNT(*) FROM payment_intents GROUP BY next_payment_method',
    'SELECT ''payment_intents MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction') > 0,
    'SELECT ''wallet_transaction.payment_method'' AS column_name, payment_method AS value, COUNT(*) AS rows_count FROM wallet_transaction GROUP BY payment_method',
    'SELECT ''wallet_transaction MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 4) wallet_transaction: reference_number و type، وفهارسها الحالية
SELECT column_name, column_type, is_nullable, column_default, character_set_name, collation_name
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction'
  AND column_name IN ('reference_number', 'type');

SELECT index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction'
GROUP BY index_name, non_unique
ORDER BY index_name;

-- 5) تكرارات (reference_number, type): إن وُجدت لا يُضاف القيد الفريد (يُطبع تحذير)
--    ومعاملات بلا مرجع (NULL): لا يشملها القيد الفريد في MySQL
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction') > 0,
    'SELECT reference_number, `type`, COUNT(*) AS rows_count, MIN(id) AS first_id, MAX(id) AS last_id
     FROM wallet_transaction WHERE reference_number IS NOT NULL
     GROUP BY reference_number, `type` HAVING COUNT(*) > 1 ORDER BY rows_count DESC LIMIT 100',
    'SELECT ''wallet_transaction MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction') > 0,
    'SELECT `type`, SUM(reference_number IS NULL) AS null_references, COUNT(*) AS rows_count,
            MAX(CHAR_LENGTH(reference_number)) AS max_reference_length
     FROM wallet_transaction GROUP BY `type`',
    'SELECT ''wallet_transaction MISSING'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 6) فهارس car_service_request الحالية (للعلم: 08 لا يضيف فهرسًا هنا؛ المتوقع وجود فهرس يبدأ بـ customer_id)
SELECT index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'car_service_request'
GROUP BY index_name, non_unique
ORDER BY index_name;

-- 7) سجل الترحيل: تعريفات 08 محفوظة سابقًا؟ (تشغيل سابق جزئي) وحالة 07
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'tears_migration_log') > 0,
    'SELECT migration, completed_at, note FROM tears_migration_log ORDER BY migration',
    'SELECT ''tears_migration_log MISSING – 08 will create it'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
