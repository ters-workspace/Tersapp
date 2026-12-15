-- =====================================================================
-- Tears – rollback of 07 (MySQL 5.7.24)
--
-- الكود الجديد يحتاج تغييرات 07؛ التراجع يعني الرجوع للكود السابق أيضًا.
-- كل أوامر الإزالة معلّقة عمدًا: راجع القسم للقراءة فقط، ثم فعّل ما تحتاجه فقط بالترتيب.
-- لا يُحذف أي صف من الجداول القديمة. حذف الجدولين الجديدين يحذف سجل الرصيد وطلبات السحب:
-- خذ نسخة منهما قبل ذلك إن كانت فيهما بيانات حقيقية.
-- =====================================================================

SET NAMES utf8mb4;

-- ---------- قراءة فقط ----------
SELECT COUNT(*) AS balance_transactions FROM coupon_balance_transactions;
SELECT COUNT(*) AS withdrawal_requests FROM coupon_withdrawal_requests;
SELECT COUNT(*) AS usages_with_payment_ref FROM coupon_usages WHERE payment_ref IS NOT NULL;
SELECT migration, completed_at, note FROM tears_migration_log;
-- إعادة القيد الفريد على request_id تفشل إن وُجد طلب له أكثر من استخدام (دفعتان):
SELECT request_id, COUNT(*) AS usages FROM coupon_usages GROUP BY request_id HAVING COUNT(*) > 1;
-- خصائص الأعمدة بعد 07 (للعلم: type/category صارت VARCHAR بنفس NULL/DEFAULT/COMMENT/الترميز؛ وعلامة KAN-109)
SELECT table_name, column_name, column_type, is_nullable, column_default, column_comment
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'notification' AND column_name IN ('type', 'category'))
    OR (table_name = 'coupons' AND column_name = 'auto_activation_pending'));

-- ---------- 1) الجداول الجديدة (تحذف بياناتها) ----------
-- DROP TABLE coupon_balance_transactions;
-- DROP TABLE coupon_withdrawal_requests;

-- ---------- 2) coupon_usages: إعادة القيود القديمة (فقط إن لم يُرجع الاستعلام أعلاه صفوفًا) ----------
-- ALTER TABLE coupon_usages ADD UNIQUE KEY uk_coupon_customer_request (coupon_id, customer_id, request_id);
-- ALTER TABLE coupon_usages ADD UNIQUE KEY uk_coupon_usages_request (request_id);
--   (الاسم الأصلي مولّد من Hibernate، على tears_local كان UK_mpbkhky32ndijfjc5i0ra2ng1؛ الاسم لا يؤثر على عمل القيد)
-- ALTER TABLE coupon_usages DROP INDEX uk_coupon_usage_payment_ref;
-- الأعمدة الجديدة لا تضر الكود القديم؛ إزالتها اختيارية:
-- ALTER TABLE coupon_usages DROP COLUMN payment_stage, DROP COLUMN payment_ref, DROP COLUMN discount_amount, DROP COLUMN paid_amount;

-- ---------- 3) coupons ----------
-- (إن تخطى 07 المفتاح أو الفهرس لوجود آخر باسم مختلف، فلا تحذف ذلك الآخر: لم ينشئه 07)
-- ALTER TABLE coupons DROP FOREIGN KEY fk_coupons_owner_customer;
-- ALTER TABLE coupons DROP INDEX idx_coupons_owner_customer;
-- ALTER TABLE coupons DROP COLUMN coupon_type, DROP COLUMN applicable_stage, DROP COLUMN owner_customer_id,
--                     DROP COLUMN reward_type, DROP COLUMN reward_value;
-- auto_activation_pending: الكود القديم لا يستخدمه، ويمكن تركه (الأبسط والأسلم).
-- إن أُزيل: يبقى صف 07_kan109_backfill في tears_migration_log، فإعادة تشغيل 07 لاحقًا تضيف العمود
-- دون إعادة تعليم الكوبونات. إزالته اختيارية:
-- ALTER TABLE coupons DROP COLUMN auto_activation_pending;
-- tears_migration_log: سجل صغير لا يضر الكود القديم؛ اتركه (حذفه يسمح بإعادة تعليم KAN-109 عند إعادة تشغيل 07).

-- ---------- 4) notification ----------
-- ALTER TABLE notification DROP INDEX uk_notification_user_dedup;
-- ALTER TABLE notification DROP INDEX idx_notification_user_read;
-- ALTER TABLE notification DROP COLUMN title_en, DROP COLUMN body_en, DROP COLUMN dedup_key, DROP COLUMN template_key;
-- type/category تبقى VARCHAR (الرجوع إلى ENUM غير مطلوب للكود القديم؛ ويفشل إن وُجدت قيم جديدة في وضع strict،
-- أو يحوّلها إلى '' بصمت في غير strict = فقد بيانات). لا تُرجعها إلى ENUM.
