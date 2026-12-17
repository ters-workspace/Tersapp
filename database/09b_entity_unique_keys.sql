-- =====================================================================
-- Tears – 09b: قيود فريدة موجودة في الـ Entities وغائبة عن Railway ولا تضيفها أي migration (MySQL 8 / 9)
--
-- مصدرها: مقارنة 09_expected_schema_reference_DO_NOT_RUN.sql بفهارس تقرير فحص Railway (10).
-- كل قيد يُضاف فقط إذا: لم يوجد فريد بنفس الأعمدة (بأي اسم)، ولا توجد قيم مكررة غير NULL.
-- إن وُجدت تكرارات يُتخطى القيد ويظهر تحذير بعدد القيم المكررة (لا يُحذف ولا يُعدَّل أي صف).
-- التكرار يُحسب بنفس collation العمود، أي بالقاعدة نفسها التي سيطبقها الفهرس الفريد.
-- هذه القيود لا يعتمد عليها تشغيل الكود (يتحقق منها الكود أو لا يحتاجها)، فهي أولوية منخفضة:
-- تخطيها لا يمنع النشر، لكن يُنصح بمعالجة التكرارات ثم إعادة التشغيل.
-- آمن للتكرار. الترتيب: بعد 09a. التراجع: احذف الفهرس بالاسم المذكور (ALTER TABLE ... DROP INDEX ...).
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- cars(plate_number_arabic) ----------
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'cars' AND non_unique = 0
    GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(column_name) = 'plate_number_arabic') u);
SET @dups := (SELECT COUNT(*) FROM (SELECT `plate_number_arabic` FROM `cars` WHERE `plate_number_arabic` IS NOT NULL
                                    GROUP BY `plate_number_arabic` HAVING COUNT(*) > 1) d);
SET @sql := CASE
    WHEN @uk_exists > 0 THEN 'SELECT ''cars.plate_number_arabic: unique key exists - skipped'' AS info'
    WHEN @dups > 0 THEN CONCAT('SELECT ''cars.plate_number_arabic: ', @dups, ' duplicated values - unique key NOT added'' AS warning')
    ELSE 'ALTER TABLE `cars` ADD CONSTRAINT uk_cars_plate_number_arabic UNIQUE (`plate_number_arabic`)' END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- chat_room(ticket_id) ----------
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'chat_room' AND non_unique = 0
    GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(column_name) = 'ticket_id') u);
SET @dups := (SELECT COUNT(*) FROM (SELECT `ticket_id` FROM `chat_room` WHERE `ticket_id` IS NOT NULL
                                    GROUP BY `ticket_id` HAVING COUNT(*) > 1) d);
SET @sql := CASE
    WHEN @uk_exists > 0 THEN 'SELECT ''chat_room.ticket_id: unique key exists - skipped'' AS info'
    WHEN @dups > 0 THEN CONCAT('SELECT ''chat_room.ticket_id: ', @dups, ' duplicated values - unique key NOT added'' AS warning')
    ELSE 'ALTER TABLE `chat_room` ADD CONSTRAINT uk_chat_room_ticket UNIQUE (`ticket_id`)' END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- payment_intents(given_id) ----------
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'payment_intents' AND non_unique = 0
    GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(column_name) = 'given_id') u);
SET @dups := (SELECT COUNT(*) FROM (SELECT `given_id` FROM `payment_intents` WHERE `given_id` IS NOT NULL
                                    GROUP BY `given_id` HAVING COUNT(*) > 1) d);
SET @sql := CASE
    WHEN @uk_exists > 0 THEN 'SELECT ''payment_intents.given_id: unique key exists - skipped'' AS info'
    WHEN @dups > 0 THEN CONCAT('SELECT ''payment_intents.given_id: ', @dups, ' duplicated values - unique key NOT added'' AS warning')
    ELSE 'ALTER TABLE `payment_intents` ADD CONSTRAINT uk_payment_intents_given_id UNIQUE (`given_id`)' END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- ticket(warranty_request_id) ----------
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'ticket' AND non_unique = 0
    GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(column_name) = 'warranty_request_id') u);
SET @dups := (SELECT COUNT(*) FROM (SELECT `warranty_request_id` FROM `ticket` WHERE `warranty_request_id` IS NOT NULL
                                    GROUP BY `warranty_request_id` HAVING COUNT(*) > 1) d);
SET @sql := CASE
    WHEN @uk_exists > 0 THEN 'SELECT ''ticket.warranty_request_id: unique key exists - skipped'' AS info'
    WHEN @dups > 0 THEN CONCAT('SELECT ''ticket.warranty_request_id: ', @dups, ' duplicated values - unique key NOT added'' AS warning')
    ELSE 'ALTER TABLE `ticket` ADD CONSTRAINT uk_ticket_warranty_request UNIQUE (`warranty_request_id`)' END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- user_device(fcm_token) ----------
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'user_device' AND non_unique = 0
    GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(column_name) = 'fcm_token') u);
SET @dups := (SELECT COUNT(*) FROM (SELECT `fcm_token` FROM `user_device` WHERE `fcm_token` IS NOT NULL
                                    GROUP BY `fcm_token` HAVING COUNT(*) > 1) d);
SET @sql := CASE
    WHEN @uk_exists > 0 THEN 'SELECT ''user_device.fcm_token: unique key exists - skipped'' AS info'
    WHEN @dups > 0 THEN CONCAT('SELECT ''user_device.fcm_token: ', @dups, ' duplicated values - unique key NOT added'' AS warning')
    ELSE 'ALTER TABLE `user_device` ADD CONSTRAINT uk_user_device_fcm_token UNIQUE (`fcm_token`)' END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- users(pending_phone_number) ----------
SET @uk_exists := (SELECT COUNT(*) FROM (
    SELECT index_name FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'users' AND non_unique = 0
    GROUP BY index_name HAVING COUNT(*) = 1 AND MAX(column_name) = 'pending_phone_number') u);
SET @dups := (SELECT COUNT(*) FROM (SELECT `pending_phone_number` FROM `users` WHERE `pending_phone_number` IS NOT NULL
                                    GROUP BY `pending_phone_number` HAVING COUNT(*) > 1) d);
SET @sql := CASE
    WHEN @uk_exists > 0 THEN 'SELECT ''users.pending_phone_number: unique key exists - skipped'' AS info'
    WHEN @dups > 0 THEN CONCAT('SELECT ''users.pending_phone_number: ', @dups, ' duplicated values - unique key NOT added'' AS warning')
    ELSE 'ALTER TABLE `users` ADD CONSTRAINT uk_users_pending_phone_number UNIQUE (`pending_phone_number`)' END;
SELECT @sql AS statement_;
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- تحقق ----------
SELECT table_name, index_name, GROUP_CONCAT(column_name ORDER BY seq_in_index) AS cols
FROM information_schema.statistics
WHERE table_schema = DATABASE() AND non_unique = 0
  AND table_name IN ('cars', 'chat_room', 'payment_intents', 'ticket', 'user_device', 'users')
GROUP BY table_name, index_name
ORDER BY table_name, index_name;

SELECT '09b done' AS info;
