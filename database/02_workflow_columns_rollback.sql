-- =====================================================================
-- Tears – تراجع 02
-- القسم 1 (افتراضي): يعيد أعمدة الحالات إلى ENUM الأصلي فقط إذا لم تُستخدم القيم الجديدة،
--   حتى لا يُقتطع أي صف. إن وُجدت قيم جديدة يتخطّى الخطوة ويعرض العدد.
-- القسم 2 (معطّل عمدًا): إزالة الأعمدة المضافة تحذف ما كُتب فيها؛ لا تفعّله إلا بعد نسخة احتياطية.
-- =====================================================================

-- ---------- القسم 1 ----------
SET @blocked := (SELECT COUNT(*) FROM car_service_request WHERE pricing_status IN ('PURCHASING', 'DUNE'));
SET @sql := (SELECT IF(COUNT(*) = 1 AND @blocked = 0,
    CONCAT('ALTER TABLE car_service_request MODIFY pricing_status ENUM(''NEW'',''PRICING'',''PRICED'') ',
           IF(MAX(is_nullable) = 'YES', 'NULL', 'NOT NULL')),
    CONCAT('SELECT ''car_service_request.pricing_status skipped; rows with new values: ', @blocked, ''' AS info'))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'car_service_request'
      AND column_name = 'pricing_status' AND data_type = 'varchar');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @blocked := (SELECT COUNT(*) FROM request_status_history WHERE pricing_status IN ('PURCHASING', 'DUNE'));
SET @sql := (SELECT IF(COUNT(*) = 1 AND @blocked = 0,
    CONCAT('ALTER TABLE request_status_history MODIFY pricing_status ENUM(''NEW'',''PRICING'',''PRICED'') ',
           IF(MAX(is_nullable) = 'YES', 'NULL', 'NOT NULL')),
    CONCAT('SELECT ''request_status_history.pricing_status skipped; rows with new values: ', @blocked, ''' AS info'))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_status_history'
      AND column_name = 'pricing_status' AND data_type = 'varchar');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @blocked := (SELECT COUNT(*) FROM request_note WHERE `type` = 'ADMIN');
SET @sql := (SELECT IF(COUNT(*) = 1 AND @blocked = 0,
    CONCAT('ALTER TABLE request_note MODIFY `type` ENUM(''CUSTOMER'',''EMPLOYEE'') ',
           IF(MAX(is_nullable) = 'YES', 'NULL', 'NOT NULL')),
    CONCAT('SELECT ''request_note.type skipped; ADMIN rows: ', @blocked, ''' AS info'))
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'request_note'
      AND column_name = 'type' AND data_type = 'varchar');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- القسم 2 (معطّل) ----------
-- الأعمدة الجديدة NULL ولا تؤثر على الكود القديم؛ تركها هو الخيار الآمن.
-- ALTER TABLE request_status_history DROP COLUMN previous_staff_status;
-- ALTER TABLE request_status_history DROP COLUMN changed_by_role;
-- ALTER TABLE request_status_history DROP COLUMN change_reason;
-- ALTER TABLE car_service_request   DROP COLUMN general_note;
-- ALTER TABLE car_service_request   DROP COLUMN selected_pricing_id;   -- أزل قيد FK الخاص به أولًا
