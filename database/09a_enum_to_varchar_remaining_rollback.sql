-- =====================================================================
-- Tears – 09a rollback: يعيد الأعمدة الأحد عشر إلى تعريف ENUM الأصلي المحفوظ في tears_migration_log.
--
-- لكل عمود: يُعاد فقط إن كان VARCHAR الآن، ووُجد تعريفه الأصلي، ولا يحتوي أي صف قيمة خارج قائمة ENUM
-- الأصلية (مثل PAYMENT_PENDING / REFUNDED / EXPIRED / ALL التي يكتبها الكود الجديد). إن وُجدت قيمة
-- كهذه يُتخطى العمود ويظهر تحذير: إعادة ENUM حينها كانت ستفشل في الوضع الصارم أو تُفرغ القيمة.
-- المقارنة حساسة لحالة الأحرف (CAST AS BINARY) ومطابقة كاملة (FIND_IN_SET على القائمة الأصلية).
-- لا حذف صفوف. أوقف التطبيق قبل التنفيذ (الكود الجديد يكتب القيم الجديدة).
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- car_service_request.customer_status ----------
SET @t := 'car_service_request'; SET @c := 'customer_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- car_service_request.payment_status ----------
SET @t := 'car_service_request'; SET @c := 'payment_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- car_service_request.next_payment_status ----------
SET @t := 'car_service_request'; SET @c := 'next_payment_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- car_service_request.service_option ----------
SET @t := 'car_service_request'; SET @c := 'service_option';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- request_status_history.customer_status ----------
SET @t := 'request_status_history'; SET @c := 'customer_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- payment_intents.initial_payment_status ----------
SET @t := 'payment_intents'; SET @c := 'initial_payment_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- payment_intents.next_payment_status ----------
SET @t := 'payment_intents'; SET @c := 'next_payment_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- payment_intents.payment_status ----------
SET @t := 'payment_intents'; SET @c := 'payment_status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- payment_intents.service_option ----------
SET @t := 'payment_intents'; SET @c := 'service_option';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- payment_invoice.status ----------
SET @t := 'payment_invoice'; SET @c := 'status';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- ticket.service_option ----------
SET @t := 'ticket'; SET @c := 'service_option';
SET @def := (SELECT note FROM tears_migration_log WHERE migration = CONCAT('09a_enum:', @t, '.', @c));
SET @vals := REPLACE(SUBSTRING_INDEX(SUBSTRING(@def, 6), ') CHARACTER SET', 1), '''', '');
SET @isvar := (SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = @t AND column_name = @c AND data_type = 'varchar');
SET @bad := -1;
SET @sql := IF(@def IS NULL OR @isvar = 0, 'DO 0',
    CONCAT('SELECT COUNT(*) INTO @bad FROM `', @t, '` WHERE `', @c, '` IS NOT NULL AND FIND_IN_SET(CAST(`', @c, '` AS BINARY), CAST(@vals AS BINARY)) = 0'));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @sql := CASE WHEN @def IS NULL THEN CONCAT('SELECT ''', @t, '.', @c, ': no saved definition - skipped'' AS info')
                 WHEN @isvar = 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': not VARCHAR - skipped'' AS info')
                 WHEN @bad <> 0 THEN CONCAT('SELECT ''', @t, '.', @c, ': ', @bad, ' rows outside the original ENUM - NOT restored'' AS warning')
                 ELSE CONCAT('ALTER TABLE `', @t, '` MODIFY `', @c, '` ', @def) END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- النتيجة ----------
SELECT table_name, column_name, column_type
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
-- سجلات tears_migration_log تبقى كأثر للتحويل.

-- ---------- اختياري: قيود CHECK الرقمية القديمة التي حذفها 09a ----------
-- 09a حذف قيد CHECK من زمن ORDINAL (مثل car_service_request_chk_1 = (`payment_status` between 0 and 3)) وحفظ نصّه
-- في tears_migration_log بالمفتاح 09a_check:{table}.{constraint}. لا يُعاد تلقائيًا: هذا القيد كان يمنع حفظ
-- EXPIRED و FAILED حتى مع ENUM. لإعادته يدويًا بعد عودة العمود إلى ENUM (اعرض النص أولًا):
SELECT migration, note AS saved_check_clause FROM tears_migration_log WHERE migration LIKE '09a\_check:%';
-- ALTER TABLE `car_service_request` ADD CONSTRAINT `car_service_request_chk_1` CHECK (`payment_status` between 0 and 3);
