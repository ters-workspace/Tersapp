-- =====================================================================
-- Tears – 08: طريقة الدفع COUPON + منع تكرار معاملات المحفظة – MySQL 5.7.24
--
-- يُشغَّل بعد 07 وقبل نشر الكود الحالي. شغّل 08_precheck_payment_methods_integrity.sql أولًا واحفظ نتيجته.
-- التراجع: 08_payment_methods_integrity_rollback.sql
--
-- (أ) أعمدة طريقة الدفع السبعة: ENUM → VARCHAR(32)
--     الكود يحفظها بالاسم (@Enumerated(EnumType.STRING)) ويضيف القيمة COUPON (أطول قيمة 9 أحرف).
--     Hibernate لا يعدّل ENUM موجودًا، فـ COUPON ستُرفض بدون هذا التحويل.
--     * أمر ALTER واحد لكل جدول: إعادة بناء واحدة للجدول، والتحويل ذري لكل جدول (كل أعمدته أو لا شيء).
--     * يحافظ على NULL/NOT NULL و DEFAULT (والافتراض الضمني لـ ENUM من نوع NOT NULL) و COMMENT
--       و CHARACTER SET و COLLATION لكل عمود؛ والقيم المخزنة تبقى حرفيًا.
--     * التعريف الأصلي لكل عمود (ومنه ترتيب قيم ENUM الذي يختلف بين الأعمدة) يُحفظ قبل التحويل
--       في tears_migration_log، ليعيده التراجع حرفيًا.
--     * تغيير نوع العمود في 5.7 يعيد نسخ الجدول ويمنع الكتابة أثناء النسخ: نفّذه في وقت هادئ.
--
-- (ب) wallet_transaction: قيد فريد على (reference_number, type)
--     كل مسارات الكود تكتب مرجعًا فريدًا لكل عملية من نفس النوع:
--       PAYMENT : REQ-IDEM:{user}:{key} / REQ-{uuid8} / FINAL-{order}:{uuid8}  (والكود يرفض تكرار المرجع أصلًا)
--       DEPOSIT : TOPUP:{intentId} / COUPON-TRANSFER:{uuid} / {uuid} لإيداع الإدارة   (والكود يتخطى المكرر)
--       REFUND  : REFUND-{orderNumber} (استرداد واحد لكل طلب)
--     القيد خط دفاع أخير في قاعدة البيانات لنفس القاعدة. MySQL يسمح بتكرار NULL في القيد الفريد،
--     فالمعاملات القديمة بلا مرجع لا تتأثر. يُضاف فقط إن لم توجد تكرارات؛ وإضافته في 5.7 لا تعيد بناء الجدول.
--
-- (ج) لا يُضاف فهرس على car_service_request: البحث الوحيد بالعميل+السيارة+الموعد (إعادة إرسال طلب كوبون 100%)
--     يُضيّقه فهرس customer_id الموجود (فهرس المفتاح الأجنبي) إلى طلبات عميل واحد.
--
-- كل خطوة مشروطة بفحص information_schema: آمنة للتكرار بعد أي فشل جزئي (أعد تشغيل الملف كاملًا).
-- لا DROP ولا TRUNCATE ولا حذف أو تعديل صفوف في جداول المشروع.
-- =====================================================================

SET NAMES utf8mb4;
SET SESSION group_concat_max_len = 16384;

-- ---------- سجل التعريفات الأصلية (نفس جدول 07؛ يُنشأ إن لم يكن موجودًا) ----------
CREATE TABLE IF NOT EXISTS `tears_migration_log` (
    migration    VARCHAR(64) NOT NULL,
    completed_at DATETIME    NOT NULL,
    note         VARCHAR(255) NULL,
    PRIMARY KEY (migration)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- يُحفظ تعريف كل عمود ما زال ENUM، مرة واحدة فقط (إعادة التشغيل لا تستبدل التعريف الأصلي).
-- المفتاح: 08_enum:{table}.{column}؛ note: التعريف الكامل كما يُكتب بعد MODIFY `col`.
-- (بدون IGNORE: لو تجاوز التعريف 255 حرفًا يتوقف السكربت هنا قبل أي تحويل، بدل حفظ تعريف مقطوع)
INSERT INTO `tears_migration_log` (migration, completed_at, note)
SELECT CONCAT('08_enum:', c.table_name, '.', c.column_name),
       UTC_TIMESTAMP(),
       CONCAT(c.column_type,
              ' CHARACTER SET ', c.character_set_name, ' COLLATE ', c.collation_name,
              IF(c.is_nullable = 'YES', ' NULL', ' NOT NULL'),
              IF(c.column_default IS NULL, '', CONCAT(' DEFAULT ', QUOTE(c.column_default))),
              IF(c.column_comment = '', '', CONCAT(' COMMENT ', QUOTE(c.column_comment))))
FROM information_schema.columns c
WHERE c.table_schema = DATABASE()
  AND c.data_type = 'enum'
  AND ((c.table_name IN ('car_service_request', 'payment_intents')
        AND c.column_name IN ('payment_method', 'initial_payment_method', 'next_payment_method'))
    OR (c.table_name = 'wallet_transaction' AND c.column_name = 'payment_method'))
  AND NOT EXISTS (SELECT 1 FROM `tears_migration_log` l
                  WHERE l.migration = CONCAT('08_enum:', c.table_name, '.', c.column_name));

-- ---------- (أ) ENUM → VARCHAR(32): أمر واحد لكل جدول، للأعمدة التي ما زالت ENUM فقط ----------
-- لكل عمود: نفس CHARACTER SET/COLLATE و NULL/NOT NULL؛ DEFAULT الصريح كما هو؛
-- و ENUM من نوع NOT NULL بلا DEFAULT صريح يأخذ أول قيمة في قائمته (افتراضه الضمني في MySQL)؛ و COMMENT كما هو.

-- car_service_request
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''car_service_request: no ENUM payment method columns – skipped'' AS info',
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
      AND column_name IN ('payment_method', 'initial_payment_method', 'next_payment_method'));
SELECT @sql AS car_service_request_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- payment_intents
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''payment_intents: no ENUM payment method columns – skipped'' AS info',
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
      AND column_name IN ('payment_method', 'initial_payment_method', 'next_payment_method'));
SELECT @sql AS payment_intents_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- wallet_transaction (الكود يكتب فيه WALLET دائمًا؛ يُحوَّل للتوافق مع نفس enum الكود)
SET @sql := (SELECT IF(COUNT(*) = 0,
    'SELECT ''wallet_transaction: payment_method is not ENUM – skipped'' AS info',
    CONCAT('ALTER TABLE `wallet_transaction` ', GROUP_CONCAT(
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
    WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction' AND data_type = 'enum'
      AND column_name = 'payment_method');
SELECT @sql AS wallet_transaction_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- (ب) wallet_transaction: قيد فريد على (reference_number, type) ----------
-- يُتخطى إن وُجد قيد فريد على نفس العمودين بنفس الترتيب (بأي اسم)، أو إن وُجدت تكرارات حالية.
SET @wt_exists := (SELECT COUNT(*) FROM information_schema.tables
                   WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction');
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction' AND non_unique = 0
    GROUP BY index_name
    HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index) = 'reference_number,type') u);
SET @dups := -1;
SET @sql := IF(@wt_exists = 1 AND @uk_exists = 0,
    'SELECT COUNT(*) INTO @dups FROM (SELECT reference_number, `type` FROM `wallet_transaction` WHERE reference_number IS NOT NULL GROUP BY reference_number, `type` HAVING COUNT(*) > 1) d',
    'SELECT ''duplicate check not needed'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE
    WHEN @wt_exists = 0 THEN 'SELECT ''wallet_transaction MISSING – unique key skipped'' AS warning'
    WHEN @uk_exists > 0 THEN 'SELECT ''unique key on wallet_transaction(reference_number, type) exists – skipped'' AS info'
    WHEN @dups > 0 THEN 'SELECT ''wallet_transaction has duplicate (reference_number, type) – unique key NOT added; see precheck section 5'' AS warning'
    ELSE 'ALTER TABLE `wallet_transaction` ADD UNIQUE KEY `uk_wallet_tx_reference_type` (`reference_number`, `type`)'
END;
SELECT @sql AS wallet_unique_key_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =====================================================================
-- Postcheck: قارن بنتيجة الفحص المسبق (الأقسام 2 و 3 و 4)
-- =====================================================================

-- 1) الأعمدة السبعة: المتوقع varchar(32) بنفس is_nullable/column_default/column_comment/الترميز السابقة
SELECT table_name, column_name, column_type, is_nullable, column_default, column_comment,
       character_set_name, collation_name,
       IF(data_type = 'varchar' AND character_maximum_length = 32, 'OK', 'NOT CONVERTED') AS result
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name IN ('car_service_request', 'payment_intents')
        AND column_name IN ('payment_method', 'initial_payment_method', 'next_payment_method'))
    OR (table_name = 'wallet_transaction' AND column_name = 'payment_method'))
ORDER BY table_name, column_name;

-- 2) التعريفات الأصلية المحفوظة للتراجع (المتوقع 7 صفوف)
SELECT migration, note FROM `tears_migration_log` WHERE migration LIKE '08\_enum:%' ORDER BY migration;

-- 3) توزيع القيم بعد التحويل: يجب أن يطابق القسم 3 في الفحص المسبق (لا قيم مفقودة ولا جديدة)
SELECT 'car_service_request.payment_method' AS column_name, payment_method AS value, COUNT(*) AS rows_count
FROM car_service_request GROUP BY payment_method
UNION ALL
SELECT 'car_service_request.initial_payment_method', initial_payment_method, COUNT(*)
FROM car_service_request GROUP BY initial_payment_method
UNION ALL
SELECT 'car_service_request.next_payment_method', next_payment_method, COUNT(*)
FROM car_service_request GROUP BY next_payment_method
UNION ALL
SELECT 'payment_intents.payment_method', payment_method, COUNT(*)
FROM payment_intents GROUP BY payment_method
UNION ALL
SELECT 'payment_intents.initial_payment_method', initial_payment_method, COUNT(*)
FROM payment_intents GROUP BY initial_payment_method
UNION ALL
SELECT 'payment_intents.next_payment_method', next_payment_method, COUNT(*)
FROM payment_intents GROUP BY next_payment_method
UNION ALL
SELECT 'wallet_transaction.payment_method', payment_method, COUNT(*)
FROM wallet_transaction GROUP BY payment_method;

-- 4) القيد الفريد على wallet_transaction (المتوقع: uk_wallet_tx_reference_type = reference_number,type ، non_unique = 0)
SELECT index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'wallet_transaction'
GROUP BY index_name, non_unique
ORDER BY index_name;

-- 5) عدد الصفوف (يجب أن يطابق القسم 1 في الفحص المسبق)
SELECT 'car_service_request' AS table_name, COUNT(*) AS rows_count FROM car_service_request
UNION ALL SELECT 'payment_intents', COUNT(*) FROM payment_intents
UNION ALL SELECT 'wallet_transaction', COUNT(*) FROM wallet_transaction;

SELECT '08 done' AS info;
