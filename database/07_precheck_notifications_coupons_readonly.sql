-- =====================================================================
-- Tears – 07 pre-check (قراءة فقط): لا يغيّر شيئًا. شغّله قبل 07_notifications_coupons.sql واحفظ نتيجته.
-- كل بند مستقل؛ لا يتوقف الفحص إن كان جدول اختياري غير موجود.
-- =====================================================================

SET NAMES utf8mb4;

-- 1) الجداول المطلوبة موجودة؟ (الجداول الثلاثة الجديدة يجب ألا تكون موجودة قبل أول تشغيل) + المحرك (المفاتيح الأجنبية تحتاج InnoDB)
SELECT t.name AS table_name,
       IF(i.table_name IS NULL, 'MISSING', 'EXISTS') AS state,
       i.engine,
       i.table_collation
FROM (SELECT 'notification' AS name UNION ALL SELECT 'coupons' UNION ALL SELECT 'coupon_usages'
      UNION ALL SELECT 'customers' UNION ALL SELECT 'users' UNION ALL SELECT 'coupon_eligible_customers'
      UNION ALL SELECT 'coupon_balance_transactions' UNION ALL SELECT 'coupon_withdrawal_requests'
      UNION ALL SELECT 'tears_migration_log') t
LEFT JOIN information_schema.tables i
       ON i.table_schema = DATABASE() AND i.table_name = t.name
ORDER BY t.name;

-- 2) أعمدة notification الحالية
SELECT column_name, column_type, is_nullable
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'notification'
ORDER BY ordinal_position;

-- 2-ب) notification.type و notification.category بالتفصيل (ENUM سيُحوّل إلى VARCHAR(64)):
--      يجب أن يحافظ التحويل على NULL/NOT NULL و DEFAULT و COMMENT و CHARACTER SET/COLLATION.
SELECT column_name, data_type, column_type, is_nullable,
       column_default,
       IF(column_default IS NULL, 'NO DEFAULT (or DEFAULT NULL)', CONCAT('DEFAULT ', QUOTE(column_default))) AS default_clause,
       column_comment, extra, character_set_name, collation_name
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name IN ('type', 'category');

-- 2-ج) أطول قيمة حالية في العمودين (يجب ألا تتجاوز 64) وعدد القيم الفارغة '' (قيم ENUM غير صالحة محفوظة)
SELECT 'type' AS column_name, MAX(CHAR_LENGTH(`type`)) AS max_length,
       SUM(`type` = '') AS empty_values, SUM(`type` IS NULL) AS null_values
FROM notification
UNION ALL
SELECT 'category', MAX(CHAR_LENGTH(category)), SUM(category = ''), SUM(category IS NULL)
FROM notification;

-- 3) أعمدة coupons و coupon_usages الحالية
SELECT table_name, column_name, column_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name IN ('coupons', 'coupon_usages')
ORDER BY table_name, ordinal_position;

-- 3-ب) أنواع الأعمدة التي ستشير إليها المفاتيح الأجنبية الجديدة مقارنة بالنوع الذي سيُنشأ (INT signed).
--      MATCH = متوافق؛ MISMATCH = سيفشل إنشاء المفتاح الأجنبي (errno 150) ويجب تعديل نوع العمود الجديد قبل التشغيل.
--      (عرض العدد مثل int(11) لا يؤثر؛ المهم int وإشارة signed/unsigned)
SELECT fk.fk_name,
       CONCAT(fk.child_table, '.', fk.child_column) AS new_column,
       'int (signed)' AS new_column_type,
       CONCAT(fk.parent_table, '.', fk.parent_column) AS referenced_column,
       c.column_type AS referenced_type,
       c.extra AS referenced_extra,
       CASE
           WHEN c.column_name IS NULL THEN 'MISSING'
           WHEN c.data_type = 'int' AND c.column_type NOT LIKE '%unsigned%' THEN 'MATCH'
           ELSE 'MISMATCH'
       END AS result
FROM (SELECT 'fk_coupons_owner_customer' AS fk_name, 'coupons' AS child_table, 'owner_customer_id' AS child_column,
             'customers' AS parent_table, 'id' AS parent_column
      UNION ALL SELECT 'fk_coupon_withdrawal_customer', 'coupon_withdrawal_requests', 'customer_id', 'customers', 'id'
      UNION ALL SELECT 'fk_coupon_balance_tx_customer', 'coupon_balance_transactions', 'customer_id', 'customers', 'id'
      UNION ALL SELECT 'fk_coupon_balance_tx_coupon', 'coupon_balance_transactions', 'coupon_id', 'coupons', 'id'
      UNION ALL SELECT 'fk_coupon_balance_tx_usage', 'coupon_balance_transactions', 'coupon_usage_id', 'coupon_usages', 'id') fk
LEFT JOIN information_schema.columns c
       ON c.table_schema = DATABASE() AND c.table_name = fk.parent_table AND c.column_name = fk.parent_column
ORDER BY fk.fk_name;

-- 3-ج) إن وُجدت الأعمدة/الجداول الجديدة مسبقًا (تشغيل سابق أو Hibernate): أنواعها الفعلية للمقارنة
--      تعليق auto_activation_pending:
--        'KAN-109 scheduled auto-activation' = أنشأه 07 (التعليم يتم مرة واحدة؛ حالته في بند 6-ب)
--        فارغ والعمود موجود = أُنشئ خارج 07 (مثل Hibernate): 07 لن يعلّم الكوبونات؛ قرّر يدويًا بنتيجة بند 6
SELECT table_name, column_name, column_type, is_nullable, column_default, column_comment
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'coupons' AND column_name IN ('owner_customer_id', 'coupon_type', 'applicable_stage',
                                                   'reward_type', 'reward_value', 'auto_activation_pending'))
    OR table_name IN ('coupon_balance_transactions', 'coupon_withdrawal_requests'))
ORDER BY table_name, ordinal_position;

-- 4) فهارس coupon_usages الحالية: القيد الفريد على request_id و uk_coupon_customer_request سيُزالان
SELECT index_name, non_unique, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columns
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'coupon_usages'
GROUP BY index_name, non_unique;

-- 5) المفاتيح الأجنبية على coupon_usages (للتأكد أن الفهارس البديلة تكفيها)
SELECT constraint_name, column_name, referenced_table_name
FROM information_schema.key_column_usage
WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND referenced_table_name IS NOT NULL;

-- 5-ب) قيود/فهارس 07 الموجودة مسبقًا (تشغيل سابق جزئي): ما يظهر هنا سيُتخطى عند إعادة التشغيل
SELECT table_name, index_name AS name, 'INDEX' AS kind
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND index_name IN ('uk_notification_user_dedup', 'idx_notification_user_read', 'idx_coupons_owner_customer',
                     'idx_coupon_usage_coupon_customer', 'idx_coupon_usage_request', 'uk_coupon_usage_payment_ref')
GROUP BY table_name, index_name
UNION ALL
SELECT table_name, constraint_name, constraint_type
FROM information_schema.table_constraints
WHERE table_schema = DATABASE() AND constraint_name = 'fk_coupons_owner_customer';

-- 6) الكوبونات التي ستُعلَّم مجدولة (KAN-109): غير مفعلة وتاريخ تفعيلها في المستقبل
--    (تُعلَّم مرة واحدة فقط في أول تشغيل يضيف العمود auto_activation_pending)
SELECT id, code, active, activation_date
FROM coupons
WHERE active = b'0' AND activation_date IS NOT NULL
  AND activation_date > (UTC_TIMESTAMP() + INTERVAL 3 HOUR);

-- 6-ج) إن كان auto_activation_pending موجودًا قبل 07 (تعليقه فارغ): 07 لن يعلّم أي كوبون.
--      هذه الكوبونات المجدولة وقيمة العلم الحالية فيها؛ العلم 0 = لن تُفعَّل تلقائيًا عند تاريخها.
--      القرار يدوي لكل كوبون (قد يكون المسؤول عطّله عمدًا).
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'auto_activation_pending') > 0,
    'SELECT id, code, active, activation_date, auto_activation_pending + 0 AS auto_activation_pending FROM coupons WHERE active = b''0'' AND activation_date IS NOT NULL AND activation_date > (UTC_TIMESTAMP() + INTERVAL 3 HOUR)',
    'SELECT ''auto_activation_pending MISSING – 07 will add it and flag the coupons in section 6'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 6-ب) هل اكتمل تعليم KAN-109 سابقًا؟ (صف في tears_migration_log = اكتمل ولن يُعاد أبدًا)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'tears_migration_log') > 0,
    'SELECT migration, completed_at, note FROM tears_migration_log WHERE migration = ''07_kan109_backfill''',
    'SELECT ''tears_migration_log MISSING – KAN-109 backfill not done yet'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 7) الكوبونات المعطلة وتاريخ تفعيلها مضى: كان المجدول القديم يعيد تفعيلها؛ بعد 07 تبقى معطلة
SELECT id, code, active, activation_date
FROM coupons
WHERE active = b'0' AND (activation_date IS NULL OR activation_date <= (UTC_TIMESTAMP() + INTERVAL 3 HOUR));

-- 8) استخدامات حالية (للعلم: لا تتغير؛ payment_ref يبقى NULL للقديمة)
SELECT COUNT(*) AS coupon_usages_rows FROM coupon_usages;

-- 9) العملاء الخاصون المرتبطون بكوبونات (KAN-140): يُعد فقط إن كان الجدول موجودًا
SET @sql := IF((SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'coupon_eligible_customers') > 0,
    'SELECT COUNT(*) AS eligible_customer_links FROM coupon_eligible_customers',
    'SELECT ''coupon_eligible_customers MISSING – count skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 10) وضع SQL (strict يجعل الأخطاء تظهر بدل تحويل القيم بصمت) ونسخة MySQL
-- innodb_large_prefix أُزيل في MySQL 8.0 (قراءته تفشل بخطأ 1193 على 8/9)، والبادئة الكبيرة مفعّلة دائمًا هناك
SELECT @@sql_mode AS sql_mode, VERSION() AS mysql_version;
SHOW VARIABLES WHERE Variable_name = 'innodb_large_prefix';
