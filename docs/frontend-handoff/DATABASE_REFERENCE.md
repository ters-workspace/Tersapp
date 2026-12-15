# مرجع قاعدة البيانات والـ Migrations

> **المصادر:**
> - كيانات JPA في `src/main/java/org/example/tears/Model/` (49 كيانًا).
> - ملفات `database/*.sql`.
> - `application*.properties`.
>
> **حدود المراجعة:** لم يُتصل بقاعدة البيانات، ولم يُشغَّل أي SQL. الأسماء مستخرجة من الكود والملفات فقط.
>
> هذا الملف للمرجعية. **الـ Frontend لا يتعامل مع قاعدة البيانات مباشرة**، لكن فهم الجداول يساعد في فهم الحقول والقيود.

## 1. معلومات عامة

| البند | القيمة |
|---|---|
| المحرك | MySQL 5.7.24 |
| الـ ORM | JPA/Hibernate. تسمية الجداول الافتراضية في Spring Boot: `CamelCase` → `snake_case`، مثل `CarServiceRequest` → `car_service_request` |
| إنشاء الجداول | **لا يوجد Migration أساسي (baseline)**. الجداول الأصلية أنشأها Hibernate (`ddl-auto=update`)، والـ Migrations من 00 إلى 08 تعديلات لاحقة |
| `application.properties` | `ddl-auto=update`. ⚠️ يعدّل المخطط تلقائيًا عند التشغيل |
| `application-local.properties` | `ddl-auto=none`. المخطط تديره الـ Migrations فقط |
| سجل الـ Migrations | جدول `tears_migration_log` (من 07). يحفظ تعريفات الأعمدة الأصلية للتراجع |

## 2. الكيانات والجداول

| الكيان | الجدول | الغرض | علاقات رئيسية |
|---|---|---|---|
| `User` | `users` | الحساب: جوال، دور، حالة، `notificationsEnabled` | 1–1 `Customer` أو `Employee`؛ 1–1 `Wallet` |
| `Customer` | `customers` | بيانات العميل | سيارات، مواقع، طلبات |
| `Employee` | `employee` | الموظف: `employeeRole`، `jobTitle`، المدينة، `mustChangePassword`، الاسم بالعربية | طلبات مسندة |
| `RefreshToken` | `refresh_tokens` | توكنات التجديد | `User` |
| `PasswordResetToken` | `password_reset_token` | رموز استعادة كلمة المرور (دقيقة واحدة) | `User` |
| `UserDevice` | `user_device` | أجهزة FCM | `User` |
| `Car`، `CarBrand`، `CarModel` | `cars`، `car_brands`، `car_models` | السيارات والماركات والموديلات | `Customer` |
| `Location` | `location` | مواقع العميل | `Customer` |
| `Appointment` | `appointment` | حجوزات المواعيد | الطلب |
| `CarServiceRequest` | `car_service_request` | **الطلب**: الحالات الثلاث، الأسعار، الدفعة الأولى، الإسناد، التسليم | معظم الجداول أدناه |
| `RequestStatusHistory`، `RequestTimeline`، `RequestNote` | `request_status_history`، `request_timeline`، `request_note` | سجل الحالات، الخط الزمني، الملاحظات | الطلب |
| `RequestImage` | `request_image` | صور الاستلام (فهرس من 01) | الطلب |
| `RequestAssignment` | `request_assignment` | سجل الإسناد | الطلب، الموظف |
| `InspectionCycle` | `inspection_cycle` | دورات الفحص: `INITIAL` و`TEST_FAILED` (05) | الطلب |
| `RequestPart` | `request_part` | القطع: الكمية، أجور العمل، السعر، حالة الدفع | الطلب |
| `RequestPartChange` | `request_part_change` | سجل تغييرات القطع (03) | القطعة |
| `PricingCycle` | `pricing_cycle` | دورات التسعير (03) | الطلب، دورة الفحص |
| `PricingReport`، `InspectionReport` | `pricing_report`، `inspection_report` | تقارير قديمة | الطلب |
| `RequestReport` | `request_report` | إصدارات تقرير الإصلاح للعميل | الطلب |
| `RequestPartDecision` | `request_part_decision` | قرار العميل لكل قطعة في كل تقرير (04) | التقرير، القطعة |
| `RequestApproval`، `CustomerApproval` | `request_approval`، `customer_approval` | الموافقات (نموذج قديم وجديد) | التقرير |
| `PurchaseTask` | `purchase_task` | مهام الشراء (05) | الطلب |
| `RepairCycle` | `repair_cycle` | دورات الإصلاح (05) | الطلب، مهمة الشراء |
| `RequestInvoice` | `request_invoice` | فواتير الشراء والإصلاح، مع قيود سلامة مركبة (05 و06) | الطلب، مهمة الشراء، دورة الإصلاح |
| `PaymentIntent` | `payment_intents` | محاولات الدفع. قيد فريد `(service_request_id, type)` | الطلب، التقرير |
| `PaymentIntentPart` | `payment_intent_part` | القطع في كل محاولة دفع (04) | المحاولة، القطعة |
| `PaymentInvoice` | `payment_invoice` | فواتير Moyasar (Invoice API) | المحاولة |
| `PaymentGatewaySetting` | `payment_gateway_setting` | إعدادات البوابات (غير مستخدمة في الدفع الفعلي) | — |
| `Wallet`، `WalletTransaction` | `wallet`، `wallet_transaction` | المحفظة والحركات. `uk_wallet_tx_reference_type` من 08 | `User` |
| `Coupon` | `coupons` | الكوبونات. أعمدة النوع والمرحلة والمالك والعمولة من 07 | المالك `Customer` |
| `CouponUsage` | `coupon_usages` | الاستخدامات. `payment_ref` فريد (07) | الكوبون، العميل، الطلب |
| `CouponBalanceTransaction` | `coupon_balance_transactions` | حركات رصيد الكوبون (07) | العميل، الكوبون |
| `CouponWithdrawalRequest` | `coupon_withdrawal_requests` | طلبات السحب البنكي (07) | العميل |
| `Notification` | `notification` | الإشعارات. `uk_notification_user_dedup (user_id, dedup_key)`؛ `idx_notification_user_read` | `User` |
| `ChatRoom`، `ChatMessage`، `MessageStatus` | `chat_room`، `chat_message`، `message_status` | الدردشة | `User`، التذكرة |
| `Ticket` | `ticket` | التذاكر: `report_id` و`part_id` (05) | الطلب، الموظفون |
| `WarrantyRequest`، `WarrantyImage`، `WarrantyStatusHistory` | `warranty_request`، `warranty_image`، `warranty_status_history` | الضمان | الطلب |
| `RequestReview` | `request_review` | التقييمات | الطلب |

> **ملاحظة:** الجداول التي لا تحمل `@Table` صريحًا كُتب اسمها هنا حسب قاعدة التسمية الافتراضية، فهي **غير مؤكدة حرفيًا**. للتحقق: `SHOW TABLES` على قاعدة تطوير، بقراءة فقط.

## 3. الـ Migrations

| # | الملف | المحتوى | حالة التطبيق |
|---|---|---|---|
| 00 | `00_precheck_readonly.sql` | فحص للقراءة فقط | — |
| 01 | `01_receiving_images_index.sql` (+ rollback) | فهرس `request_image` | **غير مؤكد**. يحدده فريق الـ Backend |
| 02 | `02_workflow_columns.sql` (+ rollback) | `change_reason`، `changed_by_role`، `general_note`، `previous_staff_status`، `selected_pricing_id` | **غير مؤكد** |
| 03 | `03_parts_pricing_reports.sql` (+ rollback) | `pricing_cycle`، `request_part_change`، أعمدة مبالغ التقرير | **غير مؤكد** |
| 04 | `04_part_approval_payment.sql` (+ precheck، rollback) | `request_part_decision`، `payment_intent_part`، `source_part_id`، `modification_requested_at` | **غير مؤكد** |
| 04b–04d | `04b`، `04c` (قراءة)؛ `04d1`–`04d3` (+ rollback) | ربط القطع المدفوعة في الطلبات القديمة | **غير مؤكد** |
| 05 | `05_purchase_repair_invoices.sql` (+ rollback) | `purchase_task`، `repair_cycle`، `inspection_cycle`، `request_invoice`؛ `ticket.part_id`/`report_id`؛ تحويل أعمدة الحالة من ENUM إلى `VARCHAR(32)` | **غير مؤكد** |
| 06 | `06_invoice_integrity.sql` (+ verify، rollback) | مفاتيح أجنبية مركبة وTriggers تضمن أن الفاتورة ومهمة الشراء ودورة الإصلاح لنفس الطلب. **يتطلب إيقاف التطبيق أثناء التشغيل** | **غير مؤكد** |
| 07 | `07_notifications_coupons.sql` (+ precheck، rollback) | الإشعارات: `title_en`، `body_en`، `dedup_key` (فريد لكل مستخدم)، `template_key`، وتحويل `type`/`category` إلى VARCHAR. الكوبونات: `coupon_type`، `applicable_stage`، `owner_customer_id`، `reward_type`، `reward_value`، `auto_activation_pending`. الاستخدامات: `payment_ref`، `payment_stage`، `discount_amount`، `paid_amount`. جداول `coupon_withdrawal_requests` و`coupon_balance_transactions` و`tears_migration_log`. تعبئة KAN-109 | ❌ **لم يُطبَّق** (حسب آخر متابعة) |
| 08 | `08_payment_methods_integrity.sql` (+ `08_precheck_payment_methods_integrity.sql`، rollback) | تحويل `payment_method` و`initial_payment_method` و`next_payment_method` من ENUM إلى `VARCHAR(32)` في `car_service_request` و`payment_intents` و`wallet_transaction` (7 أعمدة)، لدعم `COUPON`. وإضافة `uk_wallet_tx_reference_type` إن لم توجد مكررات | ❌ **لم يُطبَّق** |
| 08 (قراءة) | `08_late_payments_review_readonly.sql` | استعلام للمدفوعات الناجحة بعد انتهاء المحاولة (`PAID_AFTER_EXPIRY_REVIEW:`) | للقراءة فقط |
| 08 (مسودات قديمة) | `08_precheck_payment_methods_readonly.sql`، `08_payment_methods_rollback.sql` | مسودات سابقة محفوظة. **لا تُستخدم** | — |

**أثر عدم تطبيق 07 و08 على الـ Frontend:**

| بدون | الأثر |
|---|---|
| 07 | أخطاء عند حفظ إشعارات بحقول إنجليزية أو `dedup_key`، أو أنواع جديدة غير موجودة في ENUM القديم. أخطاء في إنشاء كوبونات بالأنواع الجديدة، وفي رصيد الكوبون والسحب |
| 08 | فشل أي دفع بطريقة `COUPON` (كوبون 100%): خطأ «Data truncated» من MySQL، ويظهر في التطبيق كـ `500` أو `DATA_CONFLICT` |

> **غير مؤكد:** حالة تطبيق 01–06 على كل بيئة. للتحقق: قراءة `tears_migration_log` إن وُجد، أو `SHOW COLUMNS` لعمود مميز من كل Migration، مثل `request_invoice` من 05.

## 4. تعارضات بين الكود وقاعدة البيانات

| التعارض | التفصيل |
|---|---|
| الحالة `PAYMENT_PENDING` | موجودة في `CustomerRequestStatus` ولا تُستخدم |
| ENUM مقابل VARCHAR | أعمدة الـ Enum في الجداول القديمة أنشأها Hibernate كـ `ENUM(...)`. أي قيمة Enum جديدة في Java تفشل حتى تُحوَّل إلى VARCHAR: حالات الطلب (05)، الإشعارات (07)، طرق الدفع (08) |
| القيد الفريد `(service_request_id, type)` | معرّف في كيان `PaymentIntent`. **غير مؤكد** وجوده في قاعدة البيانات، وأثره على تعدد محاولات `FINAL_PAYMENT` للطلب نفسه (محاولات القطع ترتبط غالبًا بالتقرير). للتحقق: `SHOW INDEX FROM payment_intents` |
| حجم ملفات الـ Migrations | 06 و07 كبيرة وفيها Triggers. تُشغَّل على نسخة اختبار أولًا، مع إيقاف التطبيق |
