-- =====================================================================
-- Tears – 09c (اختياري، بيانات؛ COMMIT يدوي): إزالة صفوف user_device المكررة بنفس fcm_token
--
-- لماذا؟ على Railway أربعة رموز FCM مسجّلة مرتين لنفس المستخدم (تسجيلان متزامنان بفارق أجزاء من الثانية):
--   المستخدم 40: (47، 48) (61، 62) (74، 75)   المستخدم 1: (54، 55)
-- NotificationService.registerDevice يستدعي findByFcmToken (Optional) فيفشل بـ HTTP 500
-- (NonUniqueResultException) كلما أعاد هذان المستخدمان تسجيل هذه الرموز (ثبت على نسخة الاختبار).
-- والتكرار يمنع 09b من إضافة القيد الفريد uk_user_device_fcm_token.
--
-- ما يفعله: لكل fcm_token مكرر يبقي صفًا واحدًا (الأحدث updated_at، ثم الأكبر id) ويحذف الباقي، فقط إذا كانت
-- كل الصفوف المكررة لنفس المستخدم (لا يُلمس رمز مشترك بين مستخدمين). الصفوف المحذوفة تُنسخ أولًا كاملة إلى
-- user_device_dedupe_backup_09c. لا جدول آخر يشير إلى user_device (لا مفاتيح أجنبية إليه).
--
-- الترتيب: بعد 09a وقبل إعادة تشغيل 09b (09b يضيف القيد عندها). شغّله في جلسة mysql تفاعلية واحدة.
-- COMMIT معلّق: إن شُغّل الملف كاملًا عبر pipe تنتهي الجلسة ويتراجع InnoDB عن الحذف.
-- التراجع بعد COMMIT (قبل 09b؛ بعده يرفض القيد الفريد الرموز المكررة):
--   INSERT INTO user_device SELECT * FROM user_device_dedupe_backup_09c;   (الجدولان بنفس البنية: CREATE ... LIKE)
-- التكرار آمن: بعد COMMIT لا تكرارات، فلا يُحذف ولا يُنسخ شيء.
-- =====================================================================

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS user_device_dedupe_backup_09c LIKE user_device;

-- ---------- معاينة (قراءة فقط) ----------
SELECT d.id, d.user_id, d.device_type, d.created_at, d.updated_at,
       CONCAT(LEFT(d.fcm_token, 6), '…') AS token_prefix,
       (SELECT COUNT(DISTINCT x.user_id) FROM user_device x WHERE x.fcm_token = d.fcm_token) AS users_with_token
FROM user_device d
WHERE d.fcm_token IN (SELECT fcm_token FROM (SELECT fcm_token FROM user_device GROUP BY fcm_token HAVING COUNT(*) > 1) t)
ORDER BY d.fcm_token, d.id;

START TRANSACTION;

-- الصفوف التي تُحذف: كل صف له "توأم" أحدث بنفس الرمز ونفس المستخدم
DROP TEMPORARY TABLE IF EXISTS tmp_09c_drop;
CREATE TEMPORARY TABLE tmp_09c_drop AS
SELECT d.id
FROM user_device d
WHERE EXISTS (SELECT 1 FROM user_device k
              WHERE k.fcm_token = d.fcm_token AND k.user_id = d.user_id AND k.id <> d.id
                AND (k.updated_at > d.updated_at OR (k.updated_at = d.updated_at AND k.id > d.id)))
  AND NOT EXISTS (SELECT 1 FROM user_device o WHERE o.fcm_token = d.fcm_token AND o.user_id <> d.user_id);

INSERT INTO user_device_dedupe_backup_09c SELECT d.* FROM user_device d JOIN tmp_09c_drop t ON t.id = d.id;
DELETE d FROM user_device d JOIN tmp_09c_drop t ON t.id = d.id;

-- ---------- مراجعة قبل COMMIT ----------
-- (الجدول المؤقت لا يُذكر مرتين في استعلام واحد في MySQL، لذا تُفصل الاستعلامات)
SELECT COUNT(*) AS rows_deleted FROM tmp_09c_drop;
SELECT COUNT(*) AS deleted_without_backup
FROM tmp_09c_drop t LEFT JOIN user_device_dedupe_backup_09c b ON b.id = t.id WHERE b.id IS NULL;
SELECT (SELECT COUNT(*) FROM user_device_dedupe_backup_09c) AS rows_in_backup,
       (SELECT COUNT(*) FROM (SELECT fcm_token FROM user_device GROUP BY fcm_token HAVING COUNT(*) > 1) t) AS duplicated_tokens_left;
-- الصف المتبقي لكل رمز محذوف: المتوقع kept_is_newest = 1 لكل سطر
SELECT b.id AS deleted_id, k.id AS kept_id, k.user_id, b.updated_at AS deleted_updated_at, k.updated_at AS kept_updated_at,
       (k.updated_at > b.updated_at OR (k.updated_at = b.updated_at AND k.id > b.id)) AS kept_is_newest
FROM user_device_dedupe_backup_09c b JOIN user_device k ON k.fcm_token = b.fcm_token
JOIN tmp_09c_drop t ON t.id = b.id ORDER BY b.id;
-- المتوقع على Railway (2026-12-17): rows_deleted = 4، rows_in_backup = 4، deleted_without_backup = 0،
-- duplicated_tokens_left = 0، والمحذوف 47 و 54 و 61 و 74 والمتبقي 48 و 55 و 62 و 75.
-- إن طابقت النتائج: COMMIT;   وإلا: ROLLBACK;
-- COMMIT;
