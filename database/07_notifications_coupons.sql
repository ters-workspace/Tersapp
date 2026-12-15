-- =====================================================================
-- Tears – 07: الإشعارات (Figma) + الكوبونات (KAN-132..139, KAN-109) – MySQL 5.7.24
--
-- لماذا؟ application-local يستخدم ddl-auto=none، والكود الجديد يحتاج:
--   (أ) notification: نسخة إنجليزية + مفتاح منع التكرار + تحويل type/category من ENUM إلى VARCHAR
--       (قيم جديدة: CAR_ADDED, ACCOUNT_UPDATED, REFUND_COMPLETED, COUPON_EXPIRING, COUPON_APPLIED, ACCOUNT).
--   (ب) coupons: نوع الكوبون، مرحلة الخصم (خدمة/تقرير)، صاحب الكوبون، العمولة.
--   (ج) coupon_usages: ربط الاستخدام بعملية الدفع ومرحلتها. وإزالة القيدين الفريدين القديمين:
--       * فريد على request_id وحده (من @OneToOne): يمنع كوبونًا في الدفعة الأولية وآخر في دفعة التقرير لنفس الطلب.
--       * uk_coupon_customer_request: يمنع نفس الكوبون في الدفعتين أو في دفعتي قطع لنفس الطلب.
--       يحل محلهما فريد payment_ref (استخدام واحد لكل عملية دفع: يمنع تكرار callback/webhook).
--       إزالة القيدين لا تحذف أي صف.
--   (د) جدولان جديدان: coupon_balance_transactions (سجل الرصيد) و coupon_withdrawal_requests (طلبات السحب).
--   (هـ) KAN-109: الكوبونات المجدولة للتفعيل مستقبلًا تُعلَّم auto_activation_pending=1 مرة واحدة فقط،
--       بمعاملة ذرية واحدة مع تسجيل الاكتمال في جدول صغير جديد tears_migration_log
--       (المجدول صار يفعّل هذه فقط؛ سابقًا كان يعيد تفعيل الكوبونات المعطلة يدويًا).
--
-- التوقيت: شغّل 07 مباشرة قبل نشر الكود الجديد، ولا تنشر الكود قبل ظهور '07 done'.
-- (الكود القديم لا يعرف auto_activation_pending: تعطيل كوبون مجدول به بعد 07 يترك العلم 1.)
--
-- كل خطوة مشروطة بفحص information_schema: آمنة للتكرار بعد أي فشل جزئي. لا DROP TABLE ولا TRUNCATE ولا حذف صفوف.
-- أوامر DDL تُحفظ فورًا في MySQL: عند الفشل أصلح السبب وأعد تشغيل الملف كاملًا من البداية.
-- شغّل 07_precheck_notifications_coupons_readonly.sql أولًا. التراجع: 07_notifications_coupons_rollback.sql
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- (أ) notification ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'title_en') = 0,
    'ALTER TABLE `notification` ADD COLUMN `title_en` VARCHAR(255) NULL',
    'SELECT ''notification.title_en exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'body_en') = 0,
    'ALTER TABLE `notification` ADD COLUMN `body_en` TEXT NULL',
    'SELECT ''notification.body_en exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'dedup_key') = 0,
    'ALTER TABLE `notification` ADD COLUMN `dedup_key` VARCHAR(191) NULL',
    'SELECT ''notification.dedup_key exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'template_key') = 0,
    'ALTER TABLE `notification` ADD COLUMN `template_key` VARCHAR(64) NULL',
    'SELECT ''notification.template_key exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- type: ENUM → VARCHAR(64) مع الحفاظ على خصائص العمود الحالية كما هي:
-- NULL/NOT NULL و DEFAULT و COMMENT و CHARACTER SET و COLLATION (القيم المخزنة تبقى حرفيًا).
SET @sql := (SELECT IF(COUNT(*) = 1,
    CONCAT('ALTER TABLE `notification` MODIFY `type` VARCHAR(64)',
           ' CHARACTER SET ', MAX(character_set_name), ' COLLATE ', MAX(collation_name),
           IF(MAX(is_nullable) = 'YES', ' NULL', ' NOT NULL'),
           IF(MAX(column_default) IS NULL, '', CONCAT(' DEFAULT ', QUOTE(MAX(column_default)))),
           IF(MAX(column_comment) = '', '', CONCAT(' COMMENT ', QUOTE(MAX(column_comment))))),
    'SELECT ''notification.type is not an ENUM – skipped'' AS info')
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'type' AND data_type = 'enum');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- category: ENUM → VARCHAR(64) مع الحفاظ على خصائص العمود الحالية كما هي:
-- NULL/NOT NULL و DEFAULT و COMMENT و CHARACTER SET و COLLATION (القيم المخزنة تبقى حرفيًا).
-- الافتراض الضمني: ENUM من نوع NOT NULL بلا DEFAULT صريح يأخذ في MySQL أول قيمة في القائمة
-- (على tears_local: 'REQUEST'). VARCHAR لا يملك افتراضًا ضمنيًا، فتُكتب هذه القيمة DEFAULT صريحًا
-- ليبقى السلوك نفسه. تُقرأ من column_type نفسه (enum('REQUEST',...) → REQUEST) لا من قيمة ثابتة.
-- DEFAULT صريح موجود → يُنقل كما هو. عمود يقبل NULL بلا DEFAULT → افتراضه NULL كما كان.
-- يخص category فقط؛ تحويل type أعلاه لم يتغير.
SET @sql := (SELECT IF(COUNT(*) = 1,
    CONCAT('ALTER TABLE `notification` MODIFY `category` VARCHAR(64)',
           ' CHARACTER SET ', MAX(character_set_name), ' COLLATE ', MAX(collation_name),
           IF(MAX(is_nullable) = 'YES', ' NULL', ' NOT NULL'),
           CASE
               WHEN MAX(column_default) IS NOT NULL
                   THEN CONCAT(' DEFAULT ', QUOTE(MAX(column_default)))
               WHEN MAX(is_nullable) = 'NO'
                   THEN CONCAT(' DEFAULT ', QUOTE(SUBSTRING_INDEX(SUBSTRING_INDEX(MAX(column_type), '''', 2), '''', -1)))
               ELSE ''
           END,
           IF(MAX(column_comment) = '', '', CONCAT(' COMMENT ', QUOTE(MAX(column_comment))))),
    'SELECT ''notification.category is not an ENUM – skipped'' AS info')
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'category' AND data_type = 'enum');
SELECT @sql AS notification_category_statement;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'notification' AND index_name = 'uk_notification_user_dedup') = 0,
    'ALTER TABLE `notification` ADD UNIQUE KEY uk_notification_user_dedup (user_id, dedup_key)',
    'SELECT ''notification.uk_notification_user_dedup exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'notification' AND index_name = 'idx_notification_user_read') = 0,
    'ALTER TABLE `notification` ADD INDEX idx_notification_user_read (user_id, is_read)',
    'SELECT ''notification.idx_notification_user_read exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- (ب) coupons ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'coupon_type') = 0,
    'ALTER TABLE `coupons` ADD COLUMN `coupon_type` VARCHAR(32) NULL',
    'SELECT ''coupons.coupon_type exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'applicable_stage') = 0,
    'ALTER TABLE `coupons` ADD COLUMN `applicable_stage` VARCHAR(16) NULL',
    'SELECT ''coupons.applicable_stage exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'owner_customer_id') = 0,
    'ALTER TABLE `coupons` ADD COLUMN `owner_customer_id` INT NULL',
    'SELECT ''coupons.owner_customer_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'reward_type') = 0,
    'ALTER TABLE `coupons` ADD COLUMN `reward_type` VARCHAR(16) NULL',
    'SELECT ''coupons.reward_type exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'reward_value') = 0,
    'ALTER TABLE `coupons` ADD COLUMN `reward_value` DOUBLE NULL',
    'SELECT ''coupons.reward_value exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- (هـ) KAN-109: auto_activation_pending + تعليم الكوبونات المجدولة مرة واحدة فقط (عملية ذرية).
-- لماذا مرة واحدة؟ الكود يضع 0 عند تعطيل المسؤول للكوبون يدويًا؛ إعادة التعليم كانت ستعيد تفعيله تلقائيًا.
-- كيف تكون ذرية؟ تعديل تعليق عمود (DDL) لا يدخل في معاملة في MySQL 5.7، لذلك يُسجَّل اكتمال التعليم
-- كصف في جدول صغير tears_migration_log داخل نفس معاملة InnoDB مع UPDATE:
--   إما يُحفظ الاثنان معًا (COMMIT) أو لا يُحفظ أي منهما (انقطاع قبل COMMIT = تراجع تلقائي للاثنين).
--   بعد الحفظ يوجد الصف، فلا يُعاد التعليم أبدًا مهما أُعيد التشغيل.
-- التعليم يشمل فقط عمودًا أنشأه 07 (تعليقه 'KAN-109 scheduled auto-activation')؛
-- عمود موجود مسبقًا بلا هذا التعليق (مثلًا أنشأه Hibernate) لا يُمس (راجع بند 3-ج في الفحص المسبق).
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'auto_activation_pending') = 0,
    'ALTER TABLE `coupons` ADD COLUMN `auto_activation_pending` BIT(1) NOT NULL DEFAULT b''0'' COMMENT ''KAN-109 scheduled auto-activation''',
    'SELECT ''coupons.auto_activation_pending exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `tears_migration_log` (
    migration    VARCHAR(64) NOT NULL,
    completed_at DATETIME    NOT NULL,
    note         VARCHAR(255) NULL,
    PRIMARY KEY (migration)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

SET @aap_by_07 := (SELECT COUNT(*) FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'coupons' AND column_name = 'auto_activation_pending'
                     AND column_comment = 'KAN-109 scheduled auto-activation');

START TRANSACTION;
-- يُدرج صف الاكتمال مرة واحدة فقط (المفتاح الأساسي يمنع التكرار؛ ويقفل الصف ضد تشغيلين متزامنين).
-- ROW_COUNT() = 1 أول مرة فقط؛ 0 إن كان التعليم قد اكتمل سابقًا.
INSERT IGNORE INTO `tears_migration_log` (migration, completed_at, note)
SELECT '07_kan109_backfill', UTC_TIMESTAMP(), 'coupons.auto_activation_pending backfill'
FROM DUAL WHERE @aap_by_07 = 1;
SET @do_backfill := ROW_COUNT();
-- كوبون غير مفعل وتاريخ تفعيله في المستقبل = مجدول (التوقيت المحلي للتطبيق Asia/Riyadh = UTC+3)
UPDATE `coupons`
   SET auto_activation_pending = b'1'
 WHERE @do_backfill = 1
   AND active = b'0'
   AND activation_date IS NOT NULL
   AND activation_date > (UTC_TIMESTAMP() + INTERVAL 3 HOUR);
SELECT @do_backfill AS kan109_backfill_ran_now, ROW_COUNT() AS kan109_coupons_flagged,
       IF(@aap_by_07 = 1, 'column created by 07',
          'auto_activation_pending existed before 07 – backfill skipped by design (see precheck 6-ج)') AS kan109_info;
COMMIT;

-- فهرس owner_customer_id: يُتخطى إن وُجد أي فهرس يبدأ بهذا العمود (مثلًا أنشأه Hibernate باسم مولّد)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'coupons'
                  AND column_name = 'owner_customer_id' AND seq_in_index = 1) = 0,
    'ALTER TABLE `coupons` ADD INDEX idx_coupons_owner_customer (owner_customer_id)',
    'SELECT ''coupons index on owner_customer_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- مفتاح owner_customer_id → customers: يُتخطى إن وُجد أي مفتاح أجنبي على هذا العمود (بأي اسم، مثل FK مولّد من Hibernate)
SET @sql := IF((SELECT COUNT(*) FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND table_name = 'coupons'
                  AND column_name = 'owner_customer_id' AND referenced_table_name IS NOT NULL) = 0,
    'ALTER TABLE `coupons` ADD CONSTRAINT fk_coupons_owner_customer FOREIGN KEY (owner_customer_id) REFERENCES `customers` (id)',
    'SELECT ''foreign key on coupons.owner_customer_id exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- الكوبونات الحالية: نوع عام ولمرحلة الخدمة والتقرير معًا (نفس السلوك السابق)
UPDATE `coupons` SET coupon_type = 'GENERAL' WHERE coupon_type IS NULL;
UPDATE `coupons` SET applicable_stage = 'BOTH' WHERE applicable_stage IS NULL;

-- ---------- (ج) coupon_usages ----------
SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND column_name = 'payment_stage') = 0,
    'ALTER TABLE `coupon_usages` ADD COLUMN `payment_stage` VARCHAR(16) NULL',
    'SELECT ''coupon_usages.payment_stage exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND column_name = 'payment_ref') = 0,
    'ALTER TABLE `coupon_usages` ADD COLUMN `payment_ref` VARCHAR(64) NULL',
    'SELECT ''coupon_usages.payment_ref exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND column_name = 'discount_amount') = 0,
    'ALTER TABLE `coupon_usages` ADD COLUMN `discount_amount` DOUBLE NULL',
    'SELECT ''coupon_usages.discount_amount exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND column_name = 'paid_amount') = 0,
    'ALTER TABLE `coupon_usages` ADD COLUMN `paid_amount` DOUBLE NULL',
    'SELECT ''coupon_usages.paid_amount exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- فهارس بديلة أولًا: مفاتيح coupon_id و request_id الأجنبية تحتاج فهرسًا قبل إزالة القيود القديمة
SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND index_name = 'idx_coupon_usage_coupon_customer') = 0,
    'ALTER TABLE `coupon_usages` ADD INDEX idx_coupon_usage_coupon_customer (coupon_id, customer_id)',
    'SELECT ''coupon_usages.idx_coupon_usage_coupon_customer exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND index_name = 'idx_coupon_usage_request') = 0,
    'ALTER TABLE `coupon_usages` ADD INDEX idx_coupon_usage_request (request_id)',
    'SELECT ''coupon_usages.idx_coupon_usage_request exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages' AND index_name = 'uk_coupon_usage_payment_ref') = 0,
    'ALTER TABLE `coupon_usages` ADD UNIQUE KEY uk_coupon_usage_payment_ref (payment_ref)',
    'SELECT ''coupon_usages.uk_coupon_usage_payment_ref exists – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- إزالة القيد الفريد على request_id وحده (اسمه مولّد من Hibernate، يُقرأ من information_schema)
SET @uk_request := (SELECT s.index_name FROM information_schema.statistics s
                    WHERE s.table_schema = DATABASE() AND s.table_name = 'coupon_usages'
                      AND s.non_unique = 0 AND s.index_name <> 'PRIMARY'
                    GROUP BY s.index_name
                    HAVING COUNT(*) = 1 AND MAX(s.column_name) = 'request_id'
                    LIMIT 1);
SET @sql := IF(@uk_request IS NULL,
    'SELECT ''unique key on coupon_usages.request_id not found – skipped'' AS info',
    CONCAT('ALTER TABLE `coupon_usages` DROP INDEX `', @uk_request, '`'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := IF((SELECT COUNT(*) FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'coupon_usages'
                  AND index_name = 'uk_coupon_customer_request') > 0,
    'ALTER TABLE `coupon_usages` DROP INDEX `uk_coupon_customer_request`',
    'SELECT ''uk_coupon_customer_request not found – skipped'' AS info');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- (د) جداول الرصيد والسحب ----------
CREATE TABLE IF NOT EXISTS `coupon_withdrawal_requests` (
    id                   INT          NOT NULL AUTO_INCREMENT,
    customer_id          INT          NOT NULL,
    amount_halalah       INT          NOT NULL,
    status               VARCHAR(16)  NOT NULL,
    iban                 VARCHAR(34)  NULL,
    customer_note        VARCHAR(500) NULL,
    admin_note           VARCHAR(500) NULL,
    payout_reference     VARCHAR(100) NULL,
    processed_by_user_id INT          NULL,
    created_at           DATETIME(6)  NOT NULL,
    processed_at         DATETIME(6)  NULL,
    PRIMARY KEY (id),
    KEY idx_coupon_withdrawal_customer (customer_id, status),
    CONSTRAINT fk_coupon_withdrawal_customer FOREIGN KEY (customer_id) REFERENCES `customers` (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS `coupon_balance_transactions` (
    id              INT          NOT NULL AUTO_INCREMENT,
    customer_id     INT          NOT NULL,
    coupon_id       INT          NULL,
    coupon_usage_id INT          NULL,
    withdrawal_id   INT          NULL,
    type            VARCHAR(32)  NOT NULL,
    balance_kind    VARCHAR(32)  NOT NULL,
    amount_halalah  INT          NOT NULL,
    reference       VARCHAR(80)  NOT NULL,
    note            VARCHAR(255) NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_coupon_balance_tx_reference (reference),
    KEY idx_coupon_balance_tx_owner (customer_id, balance_kind),
    KEY idx_coupon_balance_tx_coupon (coupon_id),
    KEY idx_coupon_balance_tx_usage (coupon_usage_id),
    KEY idx_coupon_balance_tx_withdrawal (withdrawal_id),
    CONSTRAINT fk_coupon_balance_tx_customer   FOREIGN KEY (customer_id)     REFERENCES `customers` (id),
    CONSTRAINT fk_coupon_balance_tx_coupon     FOREIGN KEY (coupon_id)       REFERENCES `coupons` (id),
    CONSTRAINT fk_coupon_balance_tx_usage      FOREIGN KEY (coupon_usage_id) REFERENCES `coupon_usages` (id),
    CONSTRAINT fk_coupon_balance_tx_withdrawal FOREIGN KEY (withdrawal_id)   REFERENCES `coupon_withdrawal_requests` (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- ---------- تحقق نهائي ----------
SELECT column_name, column_type, is_nullable, column_default, column_comment, character_set_name, collation_name
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'notification' AND column_name IN ('type', 'category'))
    OR (table_name = 'coupons' AND column_name = 'auto_activation_pending'));

SELECT migration, completed_at, note FROM `tears_migration_log` WHERE migration = '07_kan109_backfill';

SELECT '07 done' AS info;

