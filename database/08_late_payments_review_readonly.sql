-- =====================================================================
-- Tears – مراجعة الدفعات الناجحة بعد انتهاء المحاولة (قراءة فقط، للتشغيل الدوري)
--
-- قرار تجاري: المحاولة المنتهية لا تُكمَل حتى لو أكد Moyasar نجاح الدفع لاحقًا.
-- هذه المحاولات تبقى EXPIRED ويُحفظ مرجع الدفعة في pricing_message بالصيغة
-- PAID_AFTER_EXPIRY_REVIEW:<paymentId> لمراجعتها واستردادها يدويًا من لوحة Moyasar.
-- =====================================================================

SET NAMES utf8mb4;

SELECT p.id                     AS payment_intent_id,
       p.type,
       p.payment_status,
       SUBSTRING(p.pricing_message, LENGTH('PAID_AFTER_EXPIRY_REVIEW:') + 1) AS moyasar_payment_id,
       p.initial_payment_amount_halalah AS amount_halalah,
       p.customer_id,
       p.service_request_id,
       p.report_id,
       p.expires_at,
       p.created_at
FROM payment_intents p
WHERE p.pricing_message LIKE 'PAID_AFTER_EXPIRY_REVIEW:%'
ORDER BY p.id DESC;
