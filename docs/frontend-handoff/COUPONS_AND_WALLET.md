# الكوبونات والمحفظة

> المصادر:
> - `Controller/CouponController.java`، `Service/CouponService.java`، `Service/CouponBalanceService.java`
> - `Service/PricingCalculationService.java`، `Service/PaymentIntentService.java`
> - `Controller/WalletController.java`، `Service/WalletService.java`
> - `Model/Coupon.java`، `Model/CouponUsage.java`، `Enums/Coupon*.java`
>
> **شرط قاعدة البيانات:** الحقول الجديدة للكوبونات تحتاج **Migration 07**، وهي: النوع، والمرحلة، والمالك، والعمولة، ورصيد الكوبون، والسحب. والدفع بطريقة `COUPON` يحتاج **Migration 08**. لم تُطبَّق أي منهما بعد.

## الجزء الأول: الكوبونات

### 1. أنواع الكوبونات (`CouponType`)

| النوع | الوصف | مالك (`ownerCustomerId`) | عمولة للمالك | الرصيد قابل للسحب البنكي | قيود خاصة |
|---|---|---|---|---|---|
| `GENERAL` | كوبون عام من الإدارة | ممنوع | ممنوع | — | الافتراضي إن لم يُحدد النوع |
| `MARKETING` | كوبون مسوّق | **إلزامي** | **إلزامي** (`rewardType` + `rewardValue`) | ✅ نعم | — |
| `FRIENDS_FAMILY` | كوبون أصدقاء وعائلة لعميل | **إلزامي** | **إلزامي** | ❌ لا؛ تحويل للمحفظة فقط | — |
| `PERSONAL` | كوبون لعميل واحد | ممنوع | ممنوع | — | `eligibleCustomerIds` إلزامي؛ مرحلة واحدة (`SERVICE` أو `REPORT`، لا `BOTH`)؛ يُضبط `oneTimePerUser=true` تلقائيًا |

**قواعد العمولة** (`CouponBalanceService.rewardHalalah` و`earnForUsage`):

| البند | القاعدة |
|---|---|
| حساب العمولة (`CouponRewardType`) | `FIXED`: قيمة ثابتة بالريال لكل استخدام. `PERCENTAGE`: نسبة من المبلغ المدفوع فعليًا، ولا تتجاوز 100 |
| متى تُضاف | لكل استخدام مدفوع ناجح، كحركة `EARNED` في رصيد المالك، بالمرجع `EARN:USAGE:{usageId}` (مرة واحدة) |
| استثناء | لا عمولة إذا استخدم المالك كوبونه، وهو ممنوع أصلًا في التحقق |

### 2. خصائص الكوبون (`CreateCouponRequest` / `UpdateCouponRequest`)

| الحقل | النوع | ملاحظة |
|---|---|---|
| `code` | String | فريد. البحث لا يفرق بين الأحرف الكبيرة والصغيرة (`findByCodeIgnoreCase`) |
| `title`، `description` | String | — |
| `discountPercentage` | Integer | نسبة الخصم. يجب تحديدها هي أو `fixedDiscount`، أو كليهما |
| `fixedDiscount` | Integer (ريال) | خصم ثابت |
| `maxDiscountAmount` | Integer (ريال) | سقف **جزء النسبة** فقط |
| `minimumOrderPrice` | Integer (ريال) | يُقارن بالمبلغ **قبل الضريبة** (`subtotal`) |
| `usageLimit` | Integer | الحد الكلي لعدد الاستخدامات |
| `oneTimePerUser` | Boolean (افتراضي `false`) | — |
| `expiryDate` | LocalDate | ينتهي بنهاية اليوم بتوقيت الرياض |
| `activationDate` | LocalDateTime | إن كان في المستقبل، يُجدول الكوبون (`autoActivationPending`) ويفعّله مجدول لاحقًا |
| `serviceOption` | `ServiceOption` | `ALL`، أو خدمة محددة |
| `customerType` | `CouponCustomerType`: `ALL_CUSTOMERS` (افتراضي)، `NEW_CUSTOMERS`، `EXISTING_CUSTOMERS` | «جديد» = بلا طلبات سابقة |
| `eligibleCustomerIds` | List<Integer> | يحصر الكوبون في عملاء محددين |
| `couponType` | `CouponType` | انظر القسم 1 |
| `applicableStage` | `CouponStage`: `SERVICE` (الدفعة الأولى)، `REPORT` (دفعة القطع)، `BOTH` (افتراضي) | — |
| `ownerCustomerId`، `rewardType`، `rewardValue` | — | لـ `MARKETING` و`FRIENDS_FAMILY` فقط |

**ملاحظات على الإنشاء:**
- `POST /coupons/new` بدون `@Valid`، فلا تحقق تلقائي من القيود. القواعد تُفحص داخل الخدمة.
- **الرد:** كيان `Coupon` كاملًا، وليس `ApiResponse`.

### 3. كيف يصل الكوبون للعميل (التوزيع)

| الطريقة | التفاصيل |
|---|---|
| إشعار عند الإنشاء | إنشاء كوبون **نشط** يرسل إشعار `COUPON_NEW` (النوع `COUPON_AVAILABLE`) للعملاء المؤهلين: كل العملاء، أو `eligibleCustomerIds`، حسب `customerType` |
| الكوبون المجدول | لا يُرسل إشعاره عند الإنشاء، بل عند التفعيل التلقائي |
| قائمة «كوبوناتي» | `GET /api/v1/tears/coupons/customer/coupons` يعيد `List<CustomerCouponDto>` بالكوبونات الصالحة للعميل الحالي |
| الكوبونات التي يملكها (مسوّق/أصدقاء) | `GET /coupons/customer/owned` (`OwnedCouponDto` داخل `ApiResponse`): كود الكوبون، وعدد استخدامه، وعمولته |
| تذكير الانتهاء | يعمل كل ساعة، ويرسل `COUPON_EXPIRING` |
| الإدخال اليدوي | العميل يكتب الكود في شاشة الدفع |

### 4. الأهلية: ترتيب الفحص الفعلي (`CouponService.validate`)

الفحص يتوقف عند أول شرط يفشل، ويعيد رسالة واضحة (400):

1. الكوبون موجود.
2. نشط (`active`).
3. `activationDate` قد حلّ.
4. العميل ليس مالك الكوبون.
5. `customerType`: الجديد بلا طلبات سابقة، والقديم له طلب واحد على الأقل.
6. إن وُجد `eligibleCustomers`، فالعميل ضمنهم.
7. لم ينتهِ (`expiryDate`، بتوقيت الرياض).
8. `serviceOption` = `ALL` أو مطابق لخدمة الطلب.
9. المرحلة: `SERVICE` للدفعة الأولى و`REPORT` لدفعة القطع، أو `BOTH`.
10. `minimumOrderPrice` ≤ المبلغ قبل الضريبة.
11. `usageLimit` لم يُستنفد (عدد الاستخدامات المسجلة).
12. `oneTimePerUser`: لم يستخدمه هذا العميل من قبل.

> ⚠️ **سباق (Race condition):** الفحصان 11 و12 غير محميين من الطلبات المتزامنة. يمكن نظريًا أن يتجاوز استخدامان متزامنان الحد. المرجع الفريد `paymentRef` يمنع تكرار **نفس** الدفعة فقط. هذا بند مفتوح في الـ Backend.

### 5. حساب الخصم (`calculateDiscountAmount`)

```
subtotal        = سعر الخدمة + (100 إن hydraulicTruck)
withVat         = subtotal × 1.15
percentPart     = withVat × discountPercentage / 100   (مقيّد بـ maxDiscountAmount إن وُجد)
discount        = min(percentPart + fixedDiscount, withVat)
finalPrice      = withVat − discount
```

**أمثلة** (خدمة `FULL_MAINTENANCE` = 250، بلا ونش):

| الحالة | قبل الضريبة | بعد الضريبة | الكوبون | الخصم | الإجمالي |
|---|---|---|---|---|---|
| بلا كوبون | 250 | 287.50 | — | 0 | 287.50 |
| نسبة 20% | 250 | 287.50 | `discountPercentage=20` | 57.50 | 230.00 |
| نسبة 50% بسقف 100 | 250 | 287.50 | `50%`، `max=100` | 100.00 | 187.50 |
| ثابت 300 | 250 | 287.50 | `fixedDiscount=300` | 287.50 | **0 = كوبون 100%** |

### 6. التحقق قبل الدفع: `POST /api/v1/tears/coupons/validate`

- **الوصول:** `CUSTOMER`.
- **الجسم:** `ValidateCouponDto`:
  ```json
  { "couponCode": "SAVE20", "serviceOption": "FULL_MAINTENANCE", "hydraulicTruck": false, "totalPrice": 0 }
  ```
  `totalPrice` **مُتجاهَل**؛ الخادم يحسب السعر بنفسه.
- **الرد:** `PricingResponse` **دائمًا 200**، حتى لو كان الكوبون غير صالح:
  ```json
  { "couponValid": false, "message": "الكوبون منتهي", "messageKey": "...", "messageAr": "...", "messageEn": "...",
    "originalPrice": 287.5, "discount": 0.0, "vatAmount": 37.5, "finalPrice": 287.5 }
  ```
- **للعرض:** اعتمد `couponValid` وليس رمز HTTP. اعرض `finalPrice` كمبلغ مستحق.
- **المرحلة:** هذا المسار يتحقق لمرحلة `SERVICE` فقط. كوبون دفعة القطع يُتحقق منه عند تحضير الدفع النهائي (`?couponCode=`).

### 7. الكوبون في سيناريوهات الدفع

| السيناريو | ما يحدث | متى يُسجَّل الاستخدام |
|---|---|---|
| الدفعة الأولى بالبطاقة (Moyasar) مع كوبون جزئي | يُحسب المبلغ بعد الخصم، وتنشأ محاولة دفع بالمبلغ المخفّض | بعد تأكيد الدفع فقط (`recordPaidUsage` بمرجع الدفعة الفريد) |
| الدفعة الأولى بالمحفظة مع كوبون جزئي | يُخصم المبلغ المخفّض من المحفظة | في نفس المعاملة بعد نجاح الخصم |
| **الدفعة الأولى بكوبون 100%** | `POST /payment/mobile/prepare` **يؤكد الطلب فورًا** بالطريقة `COUPON`، بلا Moyasar ولا محفظة. الرد: `paymentStatus:"PAID"`، `payment.method:"COUPON"`، `amount:0`، `orderId` = **رقم الطلب** (وليس رقم المحاولة) | في نفس المعاملة، بعد إنشاء الطلب بنجاح ✅ (تحقق القرار المعتمد) |
| دفعة القطع بالبطاقة مع كوبون `REPORT`/`BOTH` | `POST /payment/mobile/final/prepare/{requestId}?couponCode=` | بعد تأكيد الدفع |
| **دفعة القطع بكوبون 100%** | `final/prepare` يعيد `status:"PAID"`، وتُعلَّم القطع مدفوعة بمبلغ 0 | في نفس المعاملة |
| دفعة القطع بالمحفظة | `POST /wallet/final/{requestId}?couponCode=` | في نفس المعاملة |
| فشل الدفع أو انتهاء المحاولة | لا يُسجل الاستخدام، ويبقى الكوبون متاحًا | — |
| إلغاء طلب مدفوع بكوبون 100% | الاسترداد 0 | الاستخدام **يبقى مسجلًا**. غير مؤكد إن كان يُعاد للعميل؛ لم أجد كود إعادة. للتحقق: `CarServiceRequestService.cancel` |

**شرط تقني:** الدفع بـ `COUPON` يكتب `payment_method='COUPON'` في الجداول. قبل Migration 08 قاعدة البيانات ترفض القيمة، فيفشل سيناريو الكوبون 100%.

### 8. رصيد الكوبون (للمالك)

| العملية | Endpoint | الجسم والقواعد |
|---|---|---|
| الرصيد | `GET /coupons/customer/balance` | `CouponBalanceDto` داخل `ApiResponse`، رصيدان: `MARKETING` و`FRIENDS_FAMILY` |
| الحركات | `GET /coupons/customer/balance/transactions?page=0&size=20` | `CouponBalanceTxType`: `EARNED`، `TRANSFERRED_TO_WALLET`، `WITHDRAWAL_REQUESTED`، `WITHDRAWAL_RETURNED` |
| تحويل للمحفظة | `POST /coupons/customer/balance/transfer-to-wallet` | `{"balanceKind":"MARKETING","amount":5000}` بالهللة (≥ 1). يُودع في المحفظة بالمرجع `COUPON-TRANSFER:...` |
| طلب سحب بنكي | `POST /coupons/customer/withdrawals` | `{"amount":10000,"iban":"SA0000000000000000000000","note":"..."}`، بشروط: `amount` ≥ 100 هللة، `iban` يطابق `^SA[0-9]{22}$`، **رصيد التسويق فقط**. المبلغ يُحجز فورًا |
| طلباتي | `GET /coupons/customer/withdrawals` | `CouponWithdrawalStatus`: `PENDING`، `PAID`، `REJECTED` |
| (أدمن) الطلبات | `GET /coupons/admin/withdrawals?status=PENDING` | — |
| (أدمن) تم التحويل | `PUT /coupons/admin/withdrawals/{id}/paid` | `{"payoutReference":"...","note":"..."}`. `payoutReference` إلزامي |
| (أدمن) رفض | `PUT /coupons/admin/withdrawals/{id}/reject` | `{"note":"السبب"}` إلزامي. يُعاد المبلغ للرصيد مرة واحدة |

### 9. إدارة الكوبونات (ADMIN)

| العملية | Endpoint | ملاحظة |
|---|---|---|
| إنشاء | `POST /coupons/new` | يعيد `Coupon` |
| تعديل | `PATCH /coupons/update/{id}` | تعديل جزئي |
| تعطيل وتفعيل | `PUT /coupons/disable/{id}`، `PUT /coupons/enable/{id}` | — |
| حذف | `DELETE /coupons/delete/{id}` | **يُرفض إن كان الكوبون مستخدمًا**: «لا يمكن حذف الكوبون لأنه مستخدم سابقًا…». البديل التعطيل |
| القوائم | `GET /coupons/all` (`List<Coupon>`)، `GET /coupons/admin/all` و`/admin/search?search=` (`CouponListDto`) | — |
| الإحصائيات | `GET /coupons/admin/stats` | `CouponStatsDto` |
| الاستخدامات | `GET /coupons/admin/{couponId}/usages` | `CouponUsageReportDto` |
| العملاء (لاختيار مالك أو عملاء مؤهلين) | `GET /coupons/admin/customers` | `AdminCouponCustomerDto`: الاسم والجوال. **بيانات شخصية؛ ADMIN فقط** |
| رصيد عميل | `GET /coupons/admin/customers/{customerId}/balance` و`/balance/transactions` | — |

---

## الجزء الثاني: المحفظة

### 1. المبادئ

| المبدأ | التفصيل |
|---|---|
| الوحدة | الرصيد بالهللة (`balance`)، ومعه `balanceSar` للعرض |
| الإنشاء | محفظة لكل مستخدم، تُنشأ مع حساب العميل |
| القفل | كل عملية كتابة تقفل صف المحفظة (`PESSIMISTIC_WRITE`)، فلا يحدث سباق على الرصيد |
| حماية الحركات من التكرار | مرجع فريد لكل حركة، مع `uk_wallet_tx_reference_type` بعد Migration 08 |
| الرصيد غير الكافي | يعود برسالة خطأ 400. لا يوجد سحب على المكشوف |

### 2. الـ Endpoints (كلها `CUSTOMER` عدا `deposit/test`)

| العملية | Endpoint | الجسم والرد |
|---|---|---|
| الرصيد | `GET /api/v1/tears/wallet/me` | `WalletResponseDto {walletId, balance (هللة), balanceSar}`، مباشرة بلا غلاف |
| الحركات | `GET /api/v1/tears/wallet/transactions` | `List<WalletTransactionResponseDto>` بالحقول: `id`، `amount` (هللة)، `amountSar`، `type` (`DEPOSIT`/`WITHDRAW`/`PAYMENT`/`REFUND`)، `paymentMethod`، `referenceNumber`، `description`، `createdAt`. **غير مؤكد:** الترتيب ووجود ترقيم الصفحات؛ لا معاملات `page` |
| شحن: تحضير | `POST /wallet/topup/mobile/prepare` | `{"amount":10000}` بالهللة (≥ 100). يعيد `MobilePaymentResponse` (انظر PAYMENTS) |
| شحن: تأكيد | `POST /wallet/topup/mobile/confirm` | `{"paymentAttemptId":1,"paymentId":"<moyasar id>"}`. يتحقق من Moyasar ويودع **مرة واحدة** بالمرجع `TOPUP:{intentId}`. يعيد `WalletResponseDto` |
| الدفعة الأولى بالمحفظة | `POST /wallet/initial` أو `POST /payment/wallet/pay-request` | نفس جسم إنشاء الطلب (`CreateRequestStepDto`). **مساران متطابقان**؛ اعتمد `/wallet/initial`. ترويسة اختيارية `Idempotency-Key` |
| دفعة القطع بالمحفظة | `POST /wallet/final/{requestId}?couponCode=` | يعيد `RequestResponseDto` |
| إيداع تجريبي | `POST /wallet/deposit/test?amount=` | **ADMIN فقط**، ويودع في محفظة الأدمن نفسه. 🔧 لا يُستخدم في التطبيق |

### 3. `Idempotency-Key` (موصى به بقوة)

- أرسل الترويسة `Idempotency-Key: <uuid جديد لكل محاولة دفع من المستخدم>` مع `/wallet/initial`.
- **التكرار:** إذا أُرسل نفس المفتاح مرة ثانية، كإعادة إرسال بعد انقطاع الشبكة، يعود `409` بدل خصم ثانٍ. المرجع `REQ-IDEM:{userId}:{key}`.
- **دون المفتاح:** يُولَّد مرجع عشوائي، فلا حماية من النقر المزدوج.
- الترويسة تُقرأ في `PaymentIntentService.payRequestWithWallet`، وهي التي يستدعيها المساران الأوليان (`/wallet/initial` و`/payment/wallet/pay-request`). أما `/wallet/final` فلا يقرؤها. دفعة القطع محمية بحالة كل قطعة (تُدفع مرة واحدة).

### 4. مراجع الحركات (للتعرف على مصدرها في الواجهة)

| `type` | المرجع | المصدر |
|---|---|---|
| `PAYMENT` | `REQ-IDEM:...` أو `REQ-xxxxxxxx` | الدفعة الأولى |
| `PAYMENT` | `FINAL-{orderNumber}:xxxxxxxx` | دفعة القطع |
| `DEPOSIT` | `TOPUP:{id}` | شحن عبر Moyasar |
| `DEPOSIT` | `COUPON-TRANSFER:...` | تحويل رصيد الكوبون |
| `DEPOSIT` | UUID | إيداع تجريبي من الأدمن |
| `REFUND` | `REFUND-{orderNumber}` | استرداد إلغاء الطلب (100% من الدفعة الأولى) |

### 5. الاسترداد

- **التلقائي:** عند إلغاء العميل للطلب قبل استلام السيارة، تعود قيمة الدفعة الأولى **كاملة إلى المحفظة** دائمًا، أيًا كانت طريقة الدفع الأصلية، ولو كانت بطاقة.
  - `RefundMethod` يحوي `ORIGINAL_PAYMENT_METHOD`، لكن الكود الحالي يرد للمحفظة فقط.
- **اليدوي:** لا يوجد Endpoint استرداد يدوي للأدمن، ولا استرداد لدفعات القطع.
