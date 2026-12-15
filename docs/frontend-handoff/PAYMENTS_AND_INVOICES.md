# الدفع و Moyasar والفواتير

> **المصادر:**
> - `Controller/PaymentIntentController.java`، `Service/PaymentIntentService.java`، `Service/PartPaymentService.java`
> - `Controller/WalletController.java`، `Controller/CustomerRequestController.java`
> - `Controller/InvoiceController.java`، `Service/InvoiceService.java`، `Security/InvoiceAccessPolicy.java`
> - `DTO/PaymentSummaryDto.java`، `DTO/MobilePaymentResponse.java`

## ⛔ القاعدة الذهبية

**لا يعتبر التطبيق أي دفعة ناجحة لمجرد عودة المستخدم من صفحة Moyasar أو من الـ SDK.** النجاح يُعرف فقط من أحد ثلاثة مصادر:

1. رد `200` من Endpoint التأكيد في الخادم (`/payment/mobile/confirm`، `/payment/mobile/final/confirm`، `/wallet/topup/mobile/confirm`)؛
2. أو حالة الطلب أو المحاولة من الخادم (`GET /payment/intent/{id}/result`، أو تفاصيل الطلب)؛
3. أو حدث `PAYMENT_STATUS_CHANGED` أو `REQUEST_CREATED` عبر WebSocket.

الصفحتان `/payment/success` و`/payment/cancel` تعرضان **نصًا ثابتًا فقط**، ولا تغيّران أي شيء ولا تدلان على النجاح.

## 1. المفاهيم

| المفهوم | التفصيل |
|---|---|
| **محاولة الدفع (`PaymentIntent`)** | تُنشأ مع كل تحضير. أنواعها (`PaymentIntentType`): `REQUEST` (الدفعة الأولى)، `FINAL_PAYMENT` (القطع)، `WALLET_TOPUP` (شحن المحفظة). حالاتها (`PaymentStatus`): `PENDING`، `INITIATED`، `PAID`، `EXPIRED`، `FAILED`، `REFUNDED` |
| **مدة الصلاحية** | **10 دقائق** من التحضير (`ATTEMPT_VALIDITY_MINUTES`) |
| **`givenId`** | معرّف فريد للمحاولة. يجب وضعه في `metadata.givenId` عند إنشاء الدفعة في Moyasar SDK، ويتحقق منه الخادم |
| **المبالغ** | `amount` في ردود التحضير **بالهللة** (Integer)، والعملة دائمًا `SAR`. أرسل نفس المبلغ والعملة بالضبط إلى Moyasar، وإلا يُرفض التأكيد (`Amount mismatch` أو `Currency mismatch`) |
| **الطلب لا يُنشأ قبل الدفع** | الدفعة الأولى هي ما ينشئ الطلب. قبلها لا يوجد `requestId` |

### طرق الدفع (`PaymentMethod`)

| القيمة | مستخدمة فعليًا؟ |
|---|---|
| `APPLE_PAY`، `MADA`، `VISA` | تُرسل في `paymentMethod` بجسم الطلب، وتُحفظ كوصف. Moyasar SDK هو من ينفذ الدفع |
| `WALLET` | ✅ الدفع بالمحفظة |
| `COUPON` | ✅ كوبون يغطي المبلغ كاملًا. **يتطلب Migration 08** |
| `TAMARA`، `TABBY`، `BASITAH` | موجودة في الـ Enum فقط. **لا يوجد تكامل** في الكود. لا تعرضها |

### `PaymentSummaryDto` (حقل `payment` في كل ردود الدفع)

```json
{
  "method": "MOYASAR",
  "stage": "INITIAL",
  "originalAmount": 287.5,
  "discountAmount": 57.5,
  "finalAmount": 230.0,
  "finalAmountHalalah": 23000,
  "currency": "SAR",
  "couponCode": "SAVE20",
  "status": "PAID",
  "requestId": 15,
  "paymentIntentId": 41,
  "paymentReference": "pay_xxx",
  "invoiceId": null,
  "checkoutUrl": null,
  "walletBalanceHalalah": null
}
```

- **`method`:** `MOYASAR`، أو `WALLET`، أو `COUPON`.
- **`stage`:** `INITIAL` أو `FINAL`.
- القيم المستخدمة فعليًا لـ `stage` في الخدمات: `INITIAL` و`FINAL` فقط.

## 2. الدفعة الأولى (إنشاء الطلب) عبر Moyasar SDK (المسار المعتمد للجوال)

```mermaid
sequenceDiagram
    participant App
    participant API as Tears API
    participant M as Moyasar
    App->>API: POST /payment/mobile/prepare (CreateRequestStepDto)
    alt كوبون يغطي 100%
        API-->>App: 200 {paymentStatus:"PAID", orderId:<requestId>, payment.method:"COUPON", amount:0}
        Note over App: انتقل لشاشة النجاح مباشرة، دون Moyasar
    else دفع عادي
        API-->>App: 200 {orderId:<intentId>, paymentAttemptId, givenId, amount(هللة), currency:"SAR", paymentStatus:"PREPARED"}
        App->>M: SDK: create payment {amount, currency:"SAR", metadata:{givenId}}
        M-->>App: payment {id, status}
        App->>API: POST /payment/mobile/confirm {paymentAttemptId, paymentId}
        API->>M: GET /v1/payments/{paymentId}
        API-->>App: 200 ConfirmMobilePaymentResponse (الطلب أُنشئ) أو 400 برسالة
        M--)API: POST /payment/webhook (احتياطي إن انقطع التطبيق)
    end
```

### `POST /api/v1/tears/payment/mobile/prepare`

- **الوصول:** `CUSTOMER`.
- **الجسم:** `CreateRequestStepDto`:

```json
{
  "carId": 3,
  "serviceOption": "FULL_MAINTENANCE",
  "hydraulicTruck": false,
  "problemDescription": "صوت في المكابح",
  "locationId": 5,
  "appointmentDate": "2026-12-20",
  "appointmentTime": "10:00:00",
  "couponCode": "SAVE20",
  "paymentMethod": "APPLE_PAY"
}
```

**قواعد الجسم:**
- الجسم بدون `@Valid`، والتحقق داخل `buildValidatedRequest`.
- **يجب** أن يكون الموعد من الأوقات المتاحة.
- **يجب** أن تكون السيارة والموقع للعميل نفسه.

**الرد:** `MobilePaymentResponse`

```json
{ "orderId": 41, "paymentAttemptId": 41, "givenId": "a1b2c3...", "amount": 23000, "currency": "SAR",
  "description": "...", "paymentStatus": "PREPARED", "payment": { "...": "PaymentSummaryDto" } }
```

> ⚠️ **تعارض في الدلالة:** معنى `orderId` يختلف حسب الحالة.
> - في الحالة العادية = رقم المحاولة.
> - في حالة الكوبون 100% = **رقم الطلب**، مع `paymentStatus:"PAID"`.
>
> اعتمد `paymentStatus` أولًا لتعرف أي الحالتين. يُقترح لاحقًا إضافة حقل `requestId` صريح في الـ Backend.

### `POST /api/v1/tears/payment/mobile/confirm`

- **الجسم:** `{"paymentAttemptId": 41, "paymentId": "<id من Moyasar>"}`
- **ما يفعله الخادم:**
  1. يتحقق من أن المحاولة للمستخدم نفسه ومن نوع `REQUEST`.
  2. يجلب الدفعة من Moyasar، ويتحقق من: `status=paid`، والمبلغ، و`SAR`، و`metadata.givenId`.
  3. ينشئ الطلب (`NEW` / `REQUEST_CREATED`).
  4. يسجل الكوبون.
  5. يرسل الإشعارات والأحداث.
- **الرد:** `ConfirmMobilePaymentResponse`:
  ```
  { requestId, orderNumber, paymentIntentId, requestStatus, serviceOption, location, appointmentDate,
    carInfo, plateNumberArabic, plateNumberEnglish, totalAmount, paymentAttemptId, paymentId,
    paymentStatus:"PAID", payment }
  ```
- **التكرار آمن (Idempotent):** إعادة نفس `paymentId` لمحاولة مدفوعة تعيد نفس الطلب، دون إنشاء طلب ثانٍ.

**أخطاء متوقعة (400):**

| الرسالة | المعنى | ماذا يفعل التطبيق |
|---|---|---|
| `Payment not completed` | Moyasar لم يُكمل الدفع بعد، أو فشل | اعرض «لم يكتمل الدفع». أعد المحاولة بعد ثوانٍ، أو ابدأ تحضيرًا جديدًا |
| `Amount mismatch` / `Currency mismatch` / `GivenId mismatch` / `Metadata missing` | الدفعة لا تطابق المحاولة | خطأ برمجي في التطبيق؛ لا تعِد المحاولة |
| `انتهت صلاحية عملية الدفع، يرجى إنشاء عملية دفع جديدة` | المحاولة انتهت قبل الدفع | ابدأ تحضيرًا جديدًا |
| `Payment is not valid for completion` | المحاولة ليست بحالة `INITIATED` | اجلب الحالة عبر `/payment/intent/{id}/result` |
| `Payment attempt not found` | رقم محاولة خاطئ | — |

### قرار انتهاء المحاولة (مُتحقق منه في الكود ✅)

- **قبل الانتهاء:** إذا دُفعت المحاولة **قبل** انتهائها، يُقبل التأكيد ولو وصل الـ Webhook أو `confirm` **بعد** الانتهاء. وقت الدفع يؤخذ من Moyasar (`updated_at`، أو وقت حدث الـ Webhook)، وليس من وقت وصول الطلب. المصدر: `PaymentIntentService:1117`.
- **بعد الانتهاء:** إذا دُفعت **بعد** الانتهاء، لا يُنشأ الطلب ولا يُخصم كوبون، وتبقى المحاولة `EXPIRED` بعلامة `PAID_AFTER_EXPIRY_REVIEW:{paymentId}` للمراجعة والاسترداد اليدوي (`PartPaymentService.markPaidAfterExpiry`).
  - المال يكون قد خُصم من العميل، **ولا يوجد Endpoint للإدارة لعرض هذه الحالات أو ردها**. يوجد استعلام قراءة فقط: `database/08_late_payments_review_readonly.sql`.
  - **للتطبيق:** اعرض رسالة «انتهت صلاحية عملية الدفع؛ إن خُصم المبلغ سيُراجع ويُعاد» ورقم الدعم.

### الـ Webhook (للخادم فقط)

`POST /api/v1/tears/payment/webhook` مسار عام. Moyasar يرسل إليه، ويتحقق الخادم من:
- `secret_token`، أو الترويسة `X-Moyasar-Token`؛
- البحث بـ `givenId`؛
- إعادة التحقق من Moyasar.

هذا يكمل الطلب إن أغلق المستخدم التطبيق قبل `confirm`. **التطبيق لا يستدعيه.** بعد العودة للتطبيق اجلب حالة المحاولة.

### الدفعة الأولى بطرق أخرى

| الطريقة | Endpoint | ملاحظة |
|---|---|---|
| المحفظة | `POST /api/v1/tears/wallet/initial` (المعتمد) أو `POST /payment/wallet/pay-request` | نفس الجسم. ترويسة `Idempotency-Key` موصى بها. الرد `RequestResponseDto` مع `payment` (`method:"WALLET"`، `walletBalanceHalalah`). كوبون 100% هنا أيضًا يؤكد بـ `COUPON` بلا خصم |
| صفحة دفع (Moyasar Invoice) | `POST /payment/checkout` | يعيد `CheckoutResponse {paymentIntentId, invoiceId, checkoutUrl, amount, payment}`. افتح `checkoutUrl` في متصفح. النتيجة تصل إلى `/payment/moyasar/callback` في الخادم. ↩️ للويب؛ **الجوال يستخدم SDK** |
| نتيجة المحاولة | `GET /payment/intent/{paymentIntentId}/result` | `RequestResponseDto` إن اكتملت. إن لم تكتمل بعد يعود 400 برسالة `Payment is not completed yet` أو `Request was not created yet`، فأعد السؤال بعد ثوانٍ |
| ⛔ إنشاء طلب بلا دفع | `POST /service-request/create` | ينشئ طلبًا **غير مدفوع** بحالة `REQUEST_CREATED`. **لا يُستخدم** |

## 3. دفعة القطع (Final Payment)

الدفع لكل قطعة معتمدة لم تُدفع. يمكن الدفع على دفعات: اعتمد بعض القطع، ثم ادفع، ثم اعتمد أخرى. كل قطعة تُدفع مرة واحدة (`PartPaymentStatus`).

| الخطوة | Endpoint | الرد |
|---|---|---|
| معاينة المبلغ (مع كوبون اختياري) | `GET /customer/requests/{requestId}/final-payment/preview?couponCode=` | `PartPaymentPreviewDto`: القطع المستحقة، المجموع، الخصم، النهائي |
| معاينة خصم الكوبون | `POST /customer/requests/{requestId}/final-payment/discount-preview` | `CouponCalculationResponse` |
| **تحضير (SDK)** | `POST /payment/mobile/final/prepare/{requestId}?couponCode=` | `FinalMobilePaymentResponse {paymentAttemptId, givenId, amount, currency, status, payment}`. مع كوبون 100%: `status:"PAID"` والقطع مدفوعة فورًا |
| **تأكيد (SDK)** | `POST /payment/mobile/final/confirm` `{paymentAttemptId, paymentId}` | `ConfirmFinalMobilePaymentResponse {requestId, paymentIntentId, paymentId, paymentStatus, requestStatus, payment}` |
| بالمحفظة | `POST /wallet/final/{requestId}?couponCode=` | `RequestResponseDto` |
| صفحة دفع (Invoice) | `POST /customer/requests/{requestId}/final-payment` أو `POST /payment/requests/{requestId}/final-payment?couponCode=` | `CheckoutResponse`. مساران مكرران؛ النتيجة في `/payment/final/callback` |
| إلغاء محاولة قيد الدفع | `POST /customer/requests/{requestId}/final-payment/{paymentIntentId}/cancel` | يحرر القطع المحجوزة (`PAYMENT_IN_PROGRESS` → `UNPAID`) |

**قواعد مهمة:**
- **الحجز:** أثناء محاولة دفع قائمة، تكون القطع محجوزة. محاولة تحضير ثانية لنفس القطع ترفض حتى تنتهي الأولى (10 دقائق) أو تُلغى.
- **السداد المتأخر:** إذا دُفعت المحاولة بعد انتهائها، تبقى القطع غير مدفوعة وتُعلَّم للمراجعة، كما في الدفعة الأولى.
- **ما بعد الدفع:** يمكن للفني الانتقال إلى `PURCHASING` أو `REPAIRING`، بشروط [BUSINESS_FLOWS](BUSINESS_FLOWS.md#3-جدول-الانتقالات-state-transition-table).
- **الإشعارات:** `PAYMENT_SUCCEEDED` / `PAYMENT_FAILED`، وحدث `PAYMENT_STATUS_CHANGED`.

## 4. شحن المحفظة

| الخطوة | Endpoint |
|---|---|
| تحضير | `POST /wallet/topup/mobile/prepare` `{"amount": 10000}` (هللة، ≥ 100) يعيد `MobilePaymentResponse` |
| Moyasar SDK | بنفس `amount` و`SAR` و`metadata.givenId` |
| تأكيد | `POST /wallet/topup/mobile/confirm` `{paymentAttemptId, paymentId}` يعيد `WalletResponseDto`، ويودع مرة واحدة فقط (`TOPUP:{id}`) |

## 5. الاسترداد

- **التلقائي:** يحدث فقط عند **إلغاء الطلب قبل استلام السيارة**، فيُرد 100% من الدفعة الأولى إلى **المحفظة**. التفاصيل في [COUPONS_AND_WALLET](COUPONS_AND_WALLET.md#5-الاسترداد).
- **غير موجود حاليًا:**
  - استرداد إلى البطاقة عبر Moyasar API؛
  - استرداد دفعات القطع؛
  - استرداد يدوي من لوحة الإدارة.

  هذه تحتاج تطويرًا في الـ Backend إن كانت مطلوبة.

## 6. الفواتير

### 6.1 فواتير الشراء والإصلاح (ملفات يرفعها الموظفون)

| البند | القيمة |
|---|---|
| الأنواع (`InvoiceType`) | `PURCHASE` (موظف التسعير بعد الشراء)، `REPAIR` (الفني لكل دورة إصلاح) |
| الرفع | فاتورة الشراء: `POST /pricing/requests/{requestId}/purchase/invoices` (multipart `file`، و`?note=` اختياري). فاتورة الإصلاح: `POST /employee/requests/{id}/repair-invoices` |
| الملفات المسموحة | PDF، JPEG، PNG، WEBP، بحد ≤ 10MB، مع SHA-256 للتحقق |
| التخزين | مجلد **خاص** (`private-uploads/`)، لا يُخدم عبر `/uploads` |
| القائمة | `GET /api/v1/tears/invoices/request/{requestId}` تعيد قائمة `InvoiceDto` |
| التفاصيل | `GET /invoices/{invoiceId}` |
| التنزيل | `GET /invoices/{invoiceId}/download` يعيد الملف مع `Content-Disposition`. استخدم `downloadPath` من `InvoiceDto` |
| الصلاحية (`InvoiceAccessPolicy`) | الأدمن، أو الموظف الذي رفعها، أو أدوار موظفين في الإعداد `tears.invoices.viewer-employee-roles`. **العميل لا يرى هذه الفواتير** |
| شرط سير العمل | `purchase/complete` يتطلب فاتورة شراء، والانتقال `REPAIRING → TESTING` يتطلب فاتورة إصلاح للدورة الحالية |

`InvoiceDto`:

```json
{ "id": 9, "requestId": 15, "type": "PURCHASE", "purchaseTaskId": 4, "repairCycleId": null, "repairCycleNumber": null,
  "reportId": 21, "reportNumber": "R-15-2", "uploadedByEmployeeId": 6, "uploadedByName": "اسم الموظف",
  "originalName": "invoice.pdf", "contentType": "application/pdf", "sizeBytes": 120044, "note": null,
  "uploadedAt": "2026-12-13T10:00:00", "downloadPath": "/api/v1/tears/invoices/9/download" }
```

> **غير مؤكد:** صيغة `reportNumber` ومسار `downloadPath`، والقيم أعلاه توضيحية. للتحقق: `InvoiceService.toDto`.

### 6.2 فاتورة العميل / تقرير التسعير

لا توجد «فاتورة ضريبية» للعميل في الكود. البديل للعميل هو **تقرير الإصلاح PDF**:

| الغرض | Endpoint |
|---|---|
| تنزيل التقرير | `GET /customer/requests/reports/{reportId}/download` (✅ مختبر أمنيًا) |
| معاينته | `GET /customer/requests/reports/{reportId}/preview` (✅ مختبر أمنيًا) |
| القائمة | `GET /customer/requests/reports?status=ALL|PENDING|...` |

بيانات الدفع (`PaymentSummaryDto`) تكفي لعرض «إيصال» داخل التطبيق.

## 7. إعدادات بوابات الدفع (ADMIN)

`/admin/payment-settings/**` (`PaymentSettingController`) لإدارة مفاتيح البوابات.

- ⚠️ `GET /admin/payment-settings/{provider}` يعيد `secretKey` كما هو، فلا تعرضه في الواجهة. اعرض حقل إدخال فقط.
- **هذه الإعدادات لا تؤثر على الدفع حاليًا:** `PaymentSettingService` لا يستخدمه إلا `PaymentSettingController`، و`PaymentIntentService` يقرأ مفتاح Moyasar من ملف الإعدادات (`@Value`). تغيير المفتاح من لوحة الإدارة لا يغيّر البوابة الفعلية.
