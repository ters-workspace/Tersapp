# سيناريوهات الربط للـ Frontend (21 سيناريو)

> **عن هذه السيناريوهات:**
> - كل سيناريو مبني على الـ Endpoints الفعلية في [API_REFERENCE.md](API_REFERENCE.md).
> - البادئة `/api/v1/tears` محذوفة من المسارات للاختصار، **ما عدا** مسارات الدردشة `/api/v1/chat` ومسار الاستمارة `/api/vehicles`.
> - كل الطلبات المحمية تحمل `Authorization: Bearer <accessToken>`.
> - الأمثلة بقيم وهمية.
>
> **حالة الاختبار:** لم يُنفَّذ أي سيناريو منها على خادم حقيقي في هذه المراجعة. منطقها مغطى جزئيًا باختبارات الوحدة، كما في [KNOWN_ISSUES_AND_TEST_STATUS.md](KNOWN_ISSUES_AND_TEST_STATUS.md).

---

## تطبيق العميل

### 1. تسجيل عميل جديد

1. `POST /auth/customer/register` بالجسم:
   ```json
   {"fullName":"عميل تجريبي","phoneNumber":"+966500000000","dateOfBirth":"1995-01-01"}
   ```
2. شاشة OTP: `POST /auth/customer/verify` بالجسم `{"phoneNumber":"+966500000000","otp":"<6 أرقام>"}`. يعيد `data` = `TokenResponseDto`.
3. احفظ `accessToken` و`refreshToken` في التخزين الآمن، ثم استدعِ `GET /auth/me` لتحصل على `userId` و`custmId`.
4. سجّل الجهاز: `POST /notifications/device` بالجسم `{"fcmToken":"...","deviceType":"ANDROID"}`.
5. افتح WebSocket واشترك في `/topic/notifications/{userId}` و`/topic/events/{userId}`.

**الأخطاء:**
- `رقم الجوال مستخدم مسبقا`: اعرض خيار الدخول.
- `Invalid OTP`: اسمح بإعادة الإدخال، أو استخدم `POST /auth/customer/resend-otp`.

### 2. دخول عميل مسجل

`POST /auth/customer/login/send-otp`، ثم `POST /auth/customer/verify`، ثم الخطوات 3–5 من السيناريو 1.

### 3. تجديد التوكن والخروج

**التجديد:**
1. عند `401` مع `error=ACCESS_TOKEN_EXPIRED`: استدعِ `POST /auth/refresh` بالجسم `{"refreshToken":"..."}`، مرة واحدة مشتركة بين كل الطلبات المعلّقة.
2. خزّن **الزوج الجديد**، ثم أعد الطلبات المعلّقة.
3. إن فشل التجديد (`REFRESH_TOKEN_INVALID`): امسح الجلسة وانتقل لشاشة الدخول.

**الخروج:**
1. `DELETE /notifications/notifications/device` بالجسم `{"fcmToken":"..."}`.
2. `POST /auth/logout` بالجسم `{"refreshToken":"..."}` (`204`).
3. امسح التوكنات، وافصل WebSocket.

### 4. إضافة سيارة

**أ) تلقائيًا بالاستمارة:**
1. `POST /cars/register/auto?mileage=40000` بـ multipart `formImage`.
2. الرد خريطة نتائج القراءة الآلية. اعرضها للمراجعة.

**ب) يدويًا:**
1. اجلب الماركات `GET /cars/brands`، ثم الموديلات `GET /cars/brands/{brandId}/models`.
2. `POST /cars/register/manual?carYear=&plateNumberArabic=&plateNumberEnglish=&mileage=&brandId=&modelId=`، مع `formImage` اختياريًا.

**بعد الإضافة:**
- إشعار `CAR_ADDED`.
- WS `/topic/cars/{userId}`.
- القائمة: `GET /cars/my-car`.

### 5. إدارة المواقع

| العملية | Endpoint |
|---|---|
| إضافة | `POST /location/add` (`LocationDto`) |
| تعديل | `PATCH /location/locations/{id}` |
| حذف | `DELETE /location/delete/{id}` |
| القائمة | `GET /service-request/my-locations` |

### 6. إنشاء طلب صيانة والدفع بالبطاقة (Moyasar SDK)

1. **الخدمات:** `GET /service-request/services`.
2. **معاينة السعر:** `POST /service-request/preview` بالجسم `{"serviceOption":"FULL_MAINTENANCE", ...}`.
3. **المواعيد:** `GET /service-request/availability?date=2026-12-20`. اعرض `AVAILABLE` فقط.
4. **الكوبون (اختياري):** `POST /coupons/validate`. اعتمد `couponValid` و`finalPrice`.
5. **التحضير:** `POST /payment/mobile/prepare` بجسم `CreateRequestStepDto`.
   - إن عاد `paymentStatus:"PAID"`، فهذا كوبون 100%: اذهب للسيناريو 8.
6. **Moyasar SDK:** نفّذ الدفع بهذه القيم:
   - `amount` من الرد (هللة)
   - `currency:"SAR"`
   - `metadata:{givenId}`
   - `description`
7. **التأكيد:** `POST /payment/mobile/confirm` بالجسم `{"paymentAttemptId","paymentId"}`، وعند `200` اعرض شاشة النجاح من بيانات الرد.
8. **عند خطأ الشبكة في التأكيد:** أعد استدعاءه بنفس القيم، فهو آمن للتكرار، أو اجلب `GET /payment/intent/{paymentAttemptId}/result`.
9. **لا تعرض النجاح** من نتيجة الـ SDK وحدها.

**الأحداث المتوقعة:**
- إشعارا `REQUEST_CREATED` و`PAYMENT_SUCCEEDED`.
- حدث `REQUEST_CREATED`.
- تحديث `/topic/current-orders/{userId}`.

### 7. إنشاء طلب والدفع بالمحفظة

1. `GET /wallet/me`: تحقق أن الرصيد (`balance` بالهللة) ≥ المبلغ.
2. `POST /wallet/initial` بنفس جسم التحضير، مع الترويسة `Idempotency-Key: <uuid>`. ولّد مفتاحًا جديدًا لكل ضغطة «ادفع» من المستخدم، وأعد استخدامه عند إعادة المحاولة بسبب الشبكة.
3. الرد: `RequestResponseDto` مع `payment.walletBalanceHalalah`.

**الأخطاء:**
- رصيد غير كافٍ: 400؛ اعرض «اشحن المحفظة» (السيناريو 12).
- `409`: الطلب نفّذ سابقًا بنفس المفتاح؛ اجلب `GET /service-request/my/current`.

### 8. كوبون يغطي الدفعة الأولى 100%

1. `POST /coupons/validate` يعيد `finalPrice: 0`. اعرض زر «تأكيد الطلب» بدل «ادفع».
2. `POST /payment/mobile/prepare` يعيد `paymentStatus:"PAID"`، و`payment.method:"COUPON"`، و`orderId` = **رقم الطلب**. لا تفتح Moyasar.
3. اعرض النجاح، ثم اجلب تفاصيل الطلب: `GET /service-request/my-request/details/{orderId}`.

> ⚠️ هذا يتطلب **Migration 08**. قبلها يفشل الخادم برمز 500.

### 9. متابعة الطلب الحالي

| الغرض | المصدر |
|---|---|
| القائمة | `GET /service-request/my/current` (`CurrentRequestDto`)، والسابقة `GET /service-request/my/past` |
| التفاصيل | `GET /service-request/my-request/details/{id}` |
| الخط الزمني | `GET /customer/requests/{id}/timeline` |
| صور الاستلام | `GET /service-request/{id}/received-image` |
| التحديث اللحظي | `/topic/current-orders/{userId}`، `/topic/request/{id}`، `/topic/events/{userId}` |

اعرض `customerStatus` حسب جدول [BUSINESS_FLOWS](BUSINESS_FLOWS.md#4-ما-يراه-العميل-وما-يراه-الموظف).

### 10. تعديل الطلب أو إلغاؤه

**التعديل:** `PATCH /service-request/update/{id}` بـ `UpdateRequestDto`، مثل الموعد والموقع.
- **غير مؤكد:** شروط الحالة المسموح فيها التعديل. للتحقق: `CarServiceRequestService.updateRequest`.

**الإلغاء:** `POST /service-request/cancel/{id}` بالجسم:
```json
{"reason":"<CancelReason>","otherReason":"مطلوب فقط مع OTHER"}
```
- **متاح:** قبل استلام السيارة فقط. أخفِ الزر من `CAR_RECEIVED` فما بعد.
- **الأثر:** استرداد 100% للمحفظة، وإشعارا `REQUEST_CANCELLED` و`REFUND_COMPLETED`، والطلب ينتقل لـ `/my/past`.

### 11. مراجعة تقرير الإصلاح والموافقة على القطع

1. يصل إشعار `QUOTATION_SENT` (`templateKey=EXTRA_COST_APPROVAL`)، ويتحول `customerStatus` إلى `WAITING_APPROVAL`.
2. `GET /customer/requests/{id}/approval` يعيد `PartApprovalReportDto`: القطع، والأسعار، و`decision`، وحالة الدفع.
3. قرار لكل قطعة:
   - `PUT /customer/requests/{id}/reports/{reportId}/parts/{partId}/decision` بالجسم `{"decision":"APPROVED"}`؛
   - أو قرارات جماعية: `PUT .../parts/decisions` بالجسم `{"decisions":[...]}`.
4. **بدائل:**
   - رفض الباقي: `PUT /customer/requests/{id}/reject` بالجسم `{"customerNote":"..."}`.
   - طلب تعديل الكميات: `PUT /customer/requests/{id}/modify`.
5. **التحديث اللحظي:** `/topic/report/{id}`.

### 12. دفع القطع المعتمدة

1. **المعاينة:** `GET /customer/requests/{id}/final-payment/preview?couponCode=`.
2. **الدفع بالبطاقة:**
   1. `POST /payment/mobile/final/prepare/{id}?couponCode=`.
   2. Moyasar SDK.
   3. `POST /payment/mobile/final/confirm`.
3. **الدفع بالمحفظة:** `POST /wallet/final/{id}?couponCode=`.
4. **إن تراجع المستخدم قبل الدفع:** `POST /customer/requests/{id}/final-payment/{paymentIntentId}/cancel` لتحرير القطع. وإلا تبقى محجوزة 10 دقائق.
5. **كوبون 100%:** `prepare` يعيد `status:"PAID"`، ولا حاجة لـ Moyasar.

### 13. شحن المحفظة

1. `POST /wallet/topup/mobile/prepare` بالجسم `{"amount":10000}` (هللة).
2. Moyasar SDK.
3. `POST /wallet/topup/mobile/confirm`.
4. حدّث `GET /wallet/me`، والحركات `GET /wallet/transactions`.

### 14. تحديد التسليم والتقييم

1. عند `READY_FOR_DELIVERY`:
   - `PUT /customer/requests/{id}/delivery` بالجسم `{"locationId":5,"deliveryDate":"2026-12-22","deliveryTime":"16:00:00"}`.
   - **بدون هذه الخطوة** لا يستطيع الفني إنهاء الطلب (`DELIVERED`).
2. بعد `DELIVERED`: `POST /service-request/review/{id}` بالجسم `{"rating":5,"comment":"..."}`.

### 15. طلب ضمان

1. **الشرط:** خلال 30 يومًا من التسليم. استخدم `warrantyEligible` في تفاصيل الطلب إن وُجد.
2. **الإنشاء:** `POST /customer/requests/{id}/warranty`، بـ multipart: `dto` (JSON نصي) + `images`.
3. **المتابعة:**
   - `GET /customer/requests/warranty`، و`GET /customer/requests/warranty/{id}/details`؛
   - WS `/topic/warranty/{userId}` و`/topic/warranty-details/{id}`.
4. **عند القبول** (`WAITING_FOR_PICKUP_INFO`): `PUT /customer/requests/{id}/delivery` لتحديد موعد الاستلام.

### 16. الكوبونات ورصيد المسوّق

| الغرض | Endpoint |
|---|---|
| كوبوناتي | `GET /coupons/customer/coupons` |
| الكوبونات التي أملكها | `GET /coupons/customer/owned` |
| الرصيد | `GET /coupons/customer/balance` |
| تحويل للمحفظة | `POST /coupons/customer/balance/transfer-to-wallet` |
| سحب بنكي (التسويق فقط) | `POST /coupons/customer/withdrawals` (`iban` بصيغة `SA` + 22 رقمًا) |
| متابعة السحب | `GET /coupons/customer/withdrawals` |

### 17. الإشعارات

| الغرض | Endpoint |
|---|---|
| القائمة | `GET /notifications/my-notification?page=0&size=20&lang=ar`. للصفحة التالية استخدم `nextCursor` حين يكون `hasMore=true` |
| العدد غير المقروء | `GET /notifications/unread-count` |
| قراءة | `PUT /notifications/notification/{id}/read`، و`PUT /notifications/read-all` |
| التنقل | عبر `action` (انظر [NOTIFICATIONS_AND_WEBSOCKET](NOTIFICATIONS_AND_WEBSOCKET.md#3-شكل-الإشعار-notificationdto)) |
| تفعيل وإطفاء | `POST /users/notifications` بالجسم `{"enabled":true}` |

### 18. الملف الشخصي وتغيير الجوال

**الملف الشخصي:** `GET /users/customer/profile`، و`PATCH /users/customer/update`.

**تغيير الجوال:**
1. `POST /users/change-phone/request?newPhone=...`
2. `POST /users/change-phone/confirm?otp=...`

> ⚠️ **التوكن الحالي يحمل رقم الجوال القديم** (`subject`)، ورد التأكيد لا يعيد توكنًا جديدًا. بعد النجاح سيعيد أي طلب `401 USER_NOT_FOUND`، **فسجّل خروج المستخدم واطلب الدخول بالرقم الجديد**.

**حذف الحساب:** ⛔ لا يوجد Endpoint آمن لحذف الحساب. `DELETE /users/delete/{userId}` غير آمن، فلا تستخدمه.

## تطبيق الموظف

### 19. يوم عمل الفني

1. **الدخول:** `POST /auth/employee/login`، ثم `POST /auth/employee/verify`.
2. **الطلبات:** `GET /employee/requests/...`، مع WS `/topic/employee-requests/{userId}` و`/topic/employee-request-count/{userId}`.
3. **الاستلام:** رفع ≥ 5 صور على `POST /employee/requests/{id}/receive/images`، فتتحول الحالة تلقائيًا إلى `RECEIVED`.
4. **الفحص:** `PUT /employee/requests/{id}/status` بالجسم `{"status":"INSPECTION_IN_PROGRESS"}`.
5. **القطع:** `POST /employee/requests/{id}/add-parts` بالجسم `{"parts":[{"name":"...","quantity":1,"laborCost":50}],"generalNote":"..."}`.
6. **التسعير:**
   1. اختيار موظف التسعير: `.../assign-pricing-employee`.
   2. `POST .../send-to-pricing`.
7. **التقرير:** بعد `REPORT_WRITING`، `POST .../reports` ثم `POST .../reports/send`.
8. **متابعة الدفع:** `GET .../parts/payment-status`.
9. **الشراء أو الإصلاح:**
   - مع شراء: `POST .../purchase/send`، ثم انتظار إكمال الشراء.
   - بدونه: `PUT .../status` إلى `REPAIRING`.
10. **فاتورة الإصلاح:** `POST .../repair-invoices`، ثم `PUT .../status` إلى `TESTING`، ثم `DELIVERY_IN_PROGRESS`، ثم `DELIVERED`.
11. **مشكلة تحتاج دعمًا:** `POST /ticket/creat`.

> أسماء المسارات الدقيقة لكل خطوة في [API_REFERENCE.md#طلبات-الموظف-الفني-employee-requests](API_REFERENCE.md).

### 20. موظف التسعير والشراء

1. **الطلبات:** `GET /pricing/requests/...`، مع WS `/topic/pricing-requests/{userId}`.
2. **التسعير:**
   1. `PUT /pricing/requests/{id}/start`.
   2. `PUT /pricing/requests/{id}/prising` (التسمية كما هي في الكود).
   3. `PUT .../finish-pricing`.
3. **الشراء:**
   1. `GET /pricing/requests/{id}/purchase`.
   2. رفع الفاتورة: `POST .../purchase/invoices` (`file`).
   3. `PUT .../purchase/complete`.

## لوحة الإدارة

### 21. إدارة الطلبات والموظفين والكوبونات

| المهمة | Endpoints |
|---|---|
| الدخول | السيناريو 19، الخطوة 1. **لا تستخدم** `auth/dev/admin-token` |
| الطلبات غير المسندة | `GET /dashboard/requests/unassigned` |
| الإسناد | `POST /admin/assignments/{requestId}/{employeeId}` |
| تغيير المسؤول | `PUT /admin/assignments/{requestId}/technician` أو `PUT .../pricing-employee` |
| تجاوز الحالة | `PUT /admin/requests/{id}/status-override` (بسبب) |
| تقارير الطلب | `GET /admin/requests/{requestId}/reports` (+ `download`/`preview`) |
| الموظفون | `/dashboard/admin/...` (إنشاء، تعطيل، قوائم). انظر [API_REFERENCE](API_REFERENCE.md#لوحة-الإدارة-admin-dashboard) |
| الكوبونات | `POST /coupons/new`، `PATCH /coupons/update/{id}`، `PUT /coupons/disable/{id}`، `GET /coupons/admin/all`، `GET /coupons/admin/stats` |
| السحوبات | `GET /coupons/admin/withdrawals?status=PENDING`، ثم `PUT .../paid` أو `PUT .../reject` |
| التذاكر | `GET /admin/tickets/...`، `PUT /admin/tickets/{id}/status` |
| الضمانات | `PUT /ticket/warranty/{id}/approve` و`/reject` |
| اللحظي | `/topic/admin/events`، و`/topic/support-tickets` |
