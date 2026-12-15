-- =====================================================================
-- Tears – rollback of 08 (MySQL 5.7.24)
--
-- الكود الحالي يحتاج 08 (طريقة الدفع COUPON): التراجع يعني الرجوع للكود السابق أولًا، وإيقاف التطبيق
-- أثناء التراجع (حتى لا تُكتب COUPON بين الفحص والتحويل).
--
-- ما يفعله (كل خطوة مشروطة وآمنة للتكرار):
--   1) يعيد كل عمود من السبعة إلى تعريفه الأصلي المحفوظ في tears_migration_log (نفس ترتيب قيم ENUM،
--      و NULL/DEFAULT/COMMENT/الترميز)، أمر واحد لكل جدول.
--      لا يُعاد جدول إن وُجدت في أحد أعمدته قيمة خارج قائمة ENUM الأصلية (COUPON أو غيرها):
--      يُطبع تحذير بعددها ويبقى الجدول VARCHAR دون أي تغيير.
--   2) يحذف القيد الفريد uk_wallet_tx_reference_type (أنشأه 08؛ الفحص المسبق أكد عدم وجوده قبل 08).
--      حذف قيد لا يحذف أي صف.
-- لا يحذف ولا يعدّل أي صف. صفوف tears_migration_log تبقى (سجل، ولا تضر الكود السابق).
--
-- الأمان: الوضع STRICT للجلسة يجعل أي قيمة غير صالحة خطأً يوقف التحويل بالكامل،
-- بدل تحويلها إلى '' بصمت (فقد بيانات في الوضع غير strict).
-- =====================================================================

SET NAMES utf8mb4;
SET SESSION group_concat_max_len = 16384;
SET SESSION sql_mode = IF(@@SESSION.sql_mode = '', 'STRICT_ALL_TABLES',
                          CONCAT(@@SESSION.sql_mode, ',STRICT_ALL_TABLES'));

-- ---------- قراءة فقط: الوضع الحالي ----------
SELECT migration, note FROM tears_migration_log WHERE migration LIKE '08\_enum:%' ORDER BY migration;

-- القيم خارج القائمة الأصلية (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH) في كل عمود
SELECT 'car_service_request.payment_method' AS column_name, payment_method AS value, COUNT(*) AS rows_count
FROM car_service_request
WHERE payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY payment_method
UNION ALL
SELECT 'car_service_request.initial_payment_method', initial_payment_method, COUNT(*)
FROM car_service_request
WHERE initial_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY initial_payment_method
UNION ALL
SELECT 'car_service_request.next_payment_method', next_payment_method, COUNT(*)
FROM car_service_request
WHERE next_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY next_payment_method
UNION ALL
SELECT 'payment_intents.payment_method', payment_method, COUNT(*)
FROM payment_intents
WHERE payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY payment_method
UNION ALL
SELECT 'payment_intents.initial_payment_method', initial_payment_method, COUNT(*)
FROM payment_intents
WHERE initial_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY initial_payment_method
UNION ALL
SELECT 'payment_intents.next_payment_method', next_payment_method, COUNT(*)
FROM payment_intents
WHERE next_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY next_payment_method
UNION ALL
SELECT 'wallet_transaction.payment_method', payment_method, COUNT(*)
FROM wallet_transaction
WHERE payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
GROUP BY payment_method;

-- ---------- 1) VARCHAR → ENUM الأصلي (لكل جدول: فقط إن لم توجد قيمة خارج القائمة) ----------

-- car_service_request
SET @bad := (SELECT COUNT(*) FROM car_service_request
             WHERE payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
                OR initial_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
                OR next_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH'));
SET @sql := (SELECT CASE
        WHEN @bad > 0 THEN CONCAT('SELECT ''car_service_request NOT restored: ', @bad,
                                  ' row(s) contain COUPON or another value outside the original ENUM'' AS warning')
        WHEN COUNT(*) = 0 THEN 'SELECT ''car_service_request: nothing to restore – skipped'' AS info'
        ELSE CONCAT('ALTER TABLE `car_service_request` ',
                    GROUP_CONCAT(CONCAT('MODIFY `', c.column_name, '` ', l.note)
                                 ORDER BY c.ordinal_position SEPARATOR ', '))
    END
    FROM information_schema.columns c
    JOIN tears_migration_log l ON l.migration = CONCAT('08_enum:', c.table_name, '.', c.column_name)
    WHERE c.table_schema = DATABASE() AND c.table_name = 'car_service_request' AND c.data_type <> 'enum');
SELECT @sql AS car_service_request_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- payment_intents
SET @bad := (SELECT COUNT(*) FROM payment_intents
             WHERE payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
                OR initial_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH')
                OR next_payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH'));
SET @sql := (SELECT CASE
        WHEN @bad > 0 THEN CONCAT('SELECT ''payment_intents NOT restored: ', @bad,
                                  ' row(s) contain COUPON or another value outside the original ENUM'' AS warning')
        WHEN COUNT(*) = 0 THEN 'SELECT ''payment_intents: nothing to restore – skipped'' AS info'
        ELSE CONCAT('ALTER TABLE `payment_intents` ',
                    GROUP_CONCAT(CONCAT('MODIFY `', c.column_name, '` ', l.note)
                                 ORDER BY c.ordinal_position SEPARATOR ', '))
    END
    FROM information_schema.columns c
    JOIN tears_migration_log l ON l.migration = CONCAT('08_enum:', c.table_name, '.', c.column_name)
    WHERE c.table_schema = DATABASE() AND c.table_name = 'payment_intents' AND c.data_type <> 'enum');
SELECT @sql AS payment_intents_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- wallet_transaction
SET @bad := (SELECT COUNT(*) FROM wallet_transaction
             WHERE payment_method NOT IN ('APPLE_PAY', 'MADA', 'VISA', 'TAMARA', 'TABBY', 'WALLET', 'BASITAH'));
SET @sql := (SELECT CASE
        WHEN @bad > 0 THEN CONCAT('SELECT ''wallet_transaction NOT restored: ', @bad,
                                  ' row(s) contain COUPON or another value outside the original ENUM'' AS warning')
        WHEN COUNT(*) = 0 THEN 'SELECT ''wallet_transaction: nothing to restore – skipped'' AS info'
        ELSE CONCAT('ALTER TABLE `wallet_transaction` ',
                    GROUP_CONCAT(CONCAT('MODIFY `', c.column_name, '` ', l.note)
                                 ORDER BY c.ordinal_position SEPARATOR ', '))
    END
    FROM information_schema.columns c
    JOIN tears_migration_log l ON l.migration = CONCAT('08_enum:', c.table_name, '.', c.column_name)
    WHERE c.table_schema = DATABASE() AND c.table_name = 'wallet_transaction' AND c.data_type <> 'enum');
SELECT @sql AS wallet_transaction_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2) القيد الفريد على wallet_transaction ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction'
                  AND index_name = 'uk_wallet_tx_reference_type') > 0,
    'ALTER TABLE `wallet_transaction` DROP INDEX `uk_wallet_tx_reference_type`',
    'SELECT ''uk_wallet_tx_reference_type not found – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- تحقق ----------
SELECT table_name, column_name, column_type, is_nullable, column_default, column_comment
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name IN ('car_service_request', 'payment_intents')
        AND column_name IN ('payment_method', 'initial_payment_method', 'next_payment_method'))
    OR (table_name = 'wallet_transaction' AND column_name = 'payment_method'))
ORDER BY table_name, column_name;

SELECT index_name, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction'
GROUP BY index_name;

SELECT 'rollback 08 done' AS info;
