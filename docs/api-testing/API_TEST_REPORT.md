# تقرير اختبار API — مشروع Tears

- **التاريخ:** 2026-12-09
- **البيئة:** محلية فقط — `http://127.0.0.1:9090` (Swagger: `/swagger-ui/index.html`)، قاعدة `tears_local` على `127.0.0.1:3311`.
- **القيود المطبّقة:** لا تعديل كود، لا SQL، لا Commit/Push، ولا أي طلب يغيّر بيانات. كل الطلبات المنفذة قراءة (GET)، أو طلبات دخول/تجديد ببيانات غير صالحة لا تكتب شيئًا.
- **حماية البيانات:** ردود الـ endpoints التي كشفت بيانات عملاء أو كوبونات حقيقية حُذفت من هذا التقرير ومن الملفات المحفوظة؛ سُجّل فقط أنها كشفت البيانات.

---

## 1. الملخص النهائي

| البند | العدد |
|---|---|
| الـ endpoints المكتشفة (من Swagger الفعلي) | **238** عملية (121 GET، 73 POST، 31 PUT، 7 PATCH، 9 DELETE تقريبًا)، في 23 Controller |
| الاختبارات المنفذة | **234** |
| PASS | **225** |
| FAIL | **9** |
| BLOCKED / NOT TESTED | كل اختبارات الأدوار (عميل/موظف/أدمن) — بانتظار توكنات تجريبية |

> مقارنة الكود بـ Swagger: الفروقات كانت فقط من endpoints معلّقة في الكود (`cars/register/authorization`، `cars/extract-user-name`) أو تعريفات على أكثر من سطر؛ Swagger يطابق الكود الفعّال.

---

## 2. المشاكل المكتشفة (مرتبة حسب الخطورة)

### حرجة — مؤكدة بالاختبار

| # | المشكلة | الدليل | المكان في الكود |
|---|---|---|---|
| 1 | **كشف بيانات العملاء بدون تسجيل دخول:** `GET /api/v1/tears/coupons/admin/customers` يرجع الاسم الكامل ورقم الجوال لكل العملاء | P029 → 200 | `CouponController.java` (`getCustomersForCouponSelection`) + `ConfigurationSecurity.java`: `.requestMatchers("/api/v1/tears/coupons/**").permitAll()` |
| 2 | **endpoints أدمن الكوبونات مفتوحة:** `coupons/all`، `coupons/admin/stats`، `coupons/admin/all`، `coupons/admin/search` ترجع 200 بدون توكن (أكواد الكوبونات، الخصومات، العملاء المؤهلون) | P025–P028 → 200 | نفس السطر في `ConfigurationSecurity.java` |

### حرجة — من قراءة الكود (لم تُنفَّذ عمدًا لأنها تكتب في القاعدة أو تعطي صلاحيات)

| # | المشكلة | المكان |
|---|---|---|
| 3 | `POST /api/v1/tears/auth/dev/admin-token` يصدر **توكن أدمن** لحساب الأدمن المضمّن رقمه في الكود لأي شخص، بدون تسجيل دخول ولا تقييد ببيئة التطوير | `AuthController.java:48`، `AuthService.java:685` |
| 4 | `DELETE /api/v1/tears/auth/dev/delete/{phone}` يحذف أي مستخدم برقم جواله، بدون تسجيل دخول | `AuthController.java:155`، `AuthService.java:395` |
| 5 | `PUT /api/v1/tears/users/dev/make-admin/{userId}` يرقّي أي مستخدم إلى ADMIN؛ يكفي أي توكن (حتى عميل) | `UserController.java:100`، `UserService.java:453` |
| 6 | `DELETE /api/v1/tears/users/delete/{userId}` مدرج في `permitAll` (بدون `/` في أوله)؛ يحذف المستخدم وسياراته. **لم يُختبر** هل Spring يطبّق النمط | `ConfigurationSecurity.java` (`"api/v1/tears/users/delete/**"`)، `UserService.java:422` |
| 7 | `POST/PATCH/PUT/DELETE` على `coupons/new`، `update/{id}`، `disable/{id}`، `enable/{id}`، `delete/{id}` مفتوحة بدون تسجيل دخول (لم تُنفَّذ) | `CouponController.java` |

### عالية / متوسطة

| # | المشكلة | الدليل | المكان |
|---|---|---|---|
| 8 | `POST /api/v1/tears/wallet/deposit/test?amount=` يضيف رصيدًا للمحفظة بدون دفع لأي مستخدم مسجّل | قراءة كود | `WalletController.java:67`، `WalletService.java:109` |
| 9 | تسجيل دخول الموظف بجسم فارغ `{}` يرجع **500** ورسالة داخلية: `Query did not return a unique result: 24 results were returned` (البحث بـ email = null) | A004 → 500 | `AuthService.loginEmployee` (`AuthService.java:190`)؛ `LoginDTO` بلا `@NotBlank` ولا `@Valid` |
| 10 | `coupons/customer/coupons` بدون توكن يرجع **500** ورسالة `Cannot invoke "User.getCustomer()" because "user" is null` (ونفس النمط في `coupons/validate`) | P030 → 500 | `CouponController.java` (`getMyCoupons`، `validate`) |
| 11 | المعامل المطلوب المفقود يرجع **500** بدل 400 (`models/search` بدون `brandId`، `availability` بدون `date`) | P015، P016 → 500 | `Advise/AdviseController.java:104` (`@ExceptionHandler(Exception.class)`) لا يعالج `MissingServletRequestParameterException` |
| 12 | رسائل الأخطاء الداخلية (استثناءات Java/Hibernate) تُعاد للعميل كما هي في ردود 500 | P030، A004 | `AdviseController.java:94–110` (`e.getMessage()`) |
| 13 | طباعة نتيجة مطابقة كلمة المرور في السجلات: `System.out.println("PASSWORD MATCH = ...")` | قراءة كود | `AuthService.java:198` |

### ملاحظات منخفضة

| # | الملاحظة | الدليل |
|---|---|---|
| 14 | بدون توكن يرجع **403**، وبتوكن غير صالح يرجع **401** — الأصح 401 في الحالتين (لا يوجد `AuthenticationEntryPoint`) | N001–N098 وW001–W093 (403)، J002–J006 (401) |
| 15 | `availability?date=2020-01-01` (تاريخ ماضٍ) يرجع كل المواعيد `AVAILABLE` | P024 |
| 16 | `auth/me` يرجع 200 مع `success:false` و`role: GUEST` بدون توكن (بالتصميم، لكن الحالة 200 مع `success:false` غير متسقة) | J001، J007–J009 |
| 17 | endpoints تجريبية موجودة في الإنتاج: `admin/assignments/test/{requestId}/{employeeId}`، `api/vehicles/test-openai` | قراءة كود |

---

## 3. ما الذي تم اختباره وما لم يُختبر

### تم
- **30 اختبار GET عام (P):** المحتوى، العلامات والموديلات، التوفر، صفحات الدفع، الكوبونات المفتوحة، مع حالات: نجاح، مورد غير موجود، نوع معامل خاطئ، معامل مفقود، تاريخ بصيغة خاطئة.
- **98 اختبار حماية (N):** كل GET محمي بدون توكن (بمعرّفات غير موجودة 999999999) → كلها رُفضت 403.
- **9 اختبارات JWT (J):** توكن غير صالح، توكن مُزوّر بتوقيع خاطئ، ترويسة بدون Bearer.
- **4 اختبارات دخول (A):** refresh بتوكن غير صالح/فارغ، دخول موظف بحساب غير موجود، وجسم فارغ.
- **93 اختبار حماية لطلبات التعديل (W):** كل POST/PUT/PATCH/DELETE محمي بدون توكن، بجسم `{}` ومعرّفات غير موجودة 999999999 (بموافقتك) → كلها رُفضت 403 قبل الوصول للكود، ولم تتغير أي بيانات.

### لم يُختبر وسبب ذلك
| السيناريو | السبب |
|---|---|
| كل اختبارات الأدوار (عميل، موظف صيانة، موظف تسعير، دعم، أدمن) وعدم امتلاك الصلاحية | لا توجد توكنات تجريبية؛ لم أستخدم `dev/admin-token` لأنه ثغرة ويكتب refresh token |
| endpoints الـ dev وحذف المستخدم والكوبونات المفتوحة للكتابة | تنفيذها يحذف/يعدّل بيانات أو يعطي صلاحيات |
| OTP (تسجيل/دخول العميل، إعادة تعيين كلمة المرور) | ترسل رسائل SMS حقيقية |
| الدفع (Moyasar)، المحفظة، الـ webhooks | عمليات مالية/حساسة |
| رفع الملفات (صور الاستلام، الفواتير، الاستمارة) | تكتب ملفات وبيانات |
| WebSocket (Chat، الإشعارات الفورية) | ليست HTTP |

---

## 4. أهم الاختبارات التي ينبغي أن تنفذيها بنفسك (بالترتيب)

1. **تأكيد الثغرات الحرجة على بيانات تجريبية فقط** (بعد نسخة احتياطية): `auth/dev/admin-token` بدون توكن، و`users/dev/make-admin/{id}` بتوكن عميل تجريبي — المتوقع حاليًا نجاحهما، والمطلوب بعد الإصلاح 401/403.
2. **`DELETE users/delete/{userId}` بدون توكن** على مستخدم تجريبي أنشأتِه لهذا الغرض — لمعرفة هل النمط بدون `/` مطبّق.
3. **صلاحيات الأدوار:** عميل يستدعي `employee/**` و`pricing/**` و`admin/**` → 403؛ موظف صيانة يستدعي `pricing/requests/{id}/start` → رفض؛ موظف يفتح طلبًا غير مسند له → رفض.
4. **مسار الطلب كاملًا على طلب تجريبي:** الاستلام (5 صور، حد 10، حذف صورة) ← الفحص ← تسجيل القطع ← التسعير ← التقرير ← قرار العميل ← الشراء ← الإصلاح ← التجربة ← التسليم.
5. **تذكرة الرجوع:** إنشاء بدون مرحلة/سبب → 400؛ إغلاق من الأدمن بدون `accepted` → رفض؛ قبول/رفض → يظهر `adminDecision`.
6. **حساب الأجور:** طلب جديد بقطعة عددها 4 وأجورها 50 → الأجور 200 في الملخص والتقرير.
7. **التحقق من المدخلات:** `{}` على `add-parts`، `creat` (تذكرة)، `status-override` → 400 برسائل عربية.
8. **الكوبونات:** بعد إغلاق `coupons/**`، تأكدي أن العميل يرى `customer/coupons` و`validate` فقط.

---

## 5. أمثلة الاختبار اليدوي من Swagger

> **طريقة الحصول على توكن:** سجّلي الدخول من Swagger عبر endpoint الدخول المناسب، انسخي `accessToken` من الرد، ثم اضغطي **Authorize** في أعلى Swagger والصقيه (بدون كلمة Bearer إن كان Swagger يضيفها). استخدمي حسابات تجريبية محلية فقط.

### Authentication

**1. دخول موظف**
- `POST /api/v1/tears/auth/employee/login` — بدون تسجيل دخول
```json
{ "email": "employee@test.local", "password": "كلمة المرور التجريبية" }
```
- المتوقع: 200 مع `accessToken` و`refreshToken`. بحساب خاطئ: 400 «بيانات الدخول غير صحيحة». بجسم `{}`: المفروض 400 (حاليًا 500 — مشكلة #9).

**2. تجديد التوكن**
- `POST /api/v1/tears/auth/refresh` — بدون تسجيل دخول
```json
{ "refreshToken": "انسخي refreshToken من رد الدخول" }
```
- المتوقع: 200 بتوكن جديد؛ بتوكن غير صالح: 401 `REFRESH_TOKEN_INVALID`.

**3. بياناتي**
- `GET /api/v1/tears/auth/me` — بتوكن
- المتوقع: `authenticated: true` مع الدور الصحيح؛ بدون توكن: `role: GUEST`.

**4. تسجيل عميل** (يرسل OTP حقيقي — رقم تجريبي فقط)
- `POST /api/v1/tears/auth/customer/register` — بدون تسجيل دخول
```json
{ "fullName": "عميل تجريبي", "phoneNumber": "+9665XXXXXXXX", "dateOfBirth": "1995-01-01" }
```
- ثم `POST /api/v1/tears/auth/customer/verify`:
```json
{ "phoneNumber": "+9665XXXXXXXX", "otp": "الرمز المستلم" }
```
- المتوقع: رقم بصيغة غير `+9665` وثمانية أرقام → 400.

### Cars (عامة)
- `GET /api/v1/tears/cars/brands` → 200 قائمة.
- `GET /api/v1/tears/cars/brands/1/models` → 200؛ `brands/abc/models` → 400.
- `GET /api/v1/tears/cars/models/search?brandId=1&keyword=cam` → 200؛ بدون `brandId` → المفروض 400 (حاليًا 500 — #11).

### Car Services (عميل)
**التوفر:** `GET /api/v1/tears/service-request/availability?date=2026-12-20` → 200 قائمة مواعيد.

**إنشاء طلب** — `POST /api/v1/tears/service-request/create` — توكن عميل
```json
{
  "carId": 1,
  "serviceOption": "BODY_PAINT",
  "hydraulicTruck": false,
  "problemDescription": "صوت طقطقة في المساعد الأمامي",
  "locationId": 1,
  "appointmentDate": "2026-12-20",
  "appointmentTime": "10:00:00",
  "couponCode": null,
  "paymentMethod": "WALLET"
}
```
- قيم `serviceOption`: `FULL_MAINTENANCE`، `BODY_PAINT`، `ELECTRONIC_CHECK`. بدون `problemDescription` → 400 «وصف المشكلة إلزامي».

**إضافة موقع** — `POST /api/v1/tears/location/add` — توكن عميل
```json
{ "lat": 21.4225, "lng": 39.8262, "address": "مكة، حي البحيرات", "title": "البيت" }
```

### Employee Requests (موظف صيانة)
1. `GET /api/v1/tears/employee/requests/my/requests` → طلباتي.
2. `POST /api/v1/tears/employee/requests/{id}/receive/images` (multipart، حقل `images`) → 5 صور تنقل الطلب إلى «تم الاستلام»؛ الصورة الحادية عشرة → «تم الوصول للحد الأقصى للصور الإضافية».
3. `DELETE /api/v1/tears/employee/requests/{id}/receive/images/{imageId}` → قبل الاستلام مسموح؛ بعده للصور الإضافية فقط.
4. `PUT /api/v1/tears/employee/requests/{id}/status`
```json
{ "status": "INSPECTION_IN_PROGRESS", "note": "بدء الفحص" }
```
5. `POST /api/v1/tears/employee/requests/{id}/add-parts`
```json
{
  "generalNote": "صوت طقطقة قوي في المساعدات الأمامية",
  "parts": [
    { "name": "مساعد أمامي", "type": "أصلي", "quantity": 2, "laborCost": 50,
      "notes": "المساعد الأمامي تالف ويحتاج تغيير" }
  ]
}
```
- `generalNote` و`notes` بين 10 و250 حرفًا، وإلا 400.
6. `GET /api/v1/tears/employee/requests/{id}/pricing-summary` → يظهر `totalWithVat`.

### Pricing (موظف تسعير)
1. `PUT /api/v1/tears/pricing/requests/{requestId}/start` → يبدأ التسعير.
2. `PUT /api/v1/tears/pricing/requests/{requestId}/prising`
```json
{ "parts": [ { "partId": 10, "finalPrice": 200 } ] }
```
3. `PUT /api/v1/tears/pricing/requests/{requestId}/finish-pricing` → «تم التسعير».
4. `GET /api/v1/tears/pricing/requests/{id}/details` → `timeline` بالعربي، `customerDecision`، `documents`.

### Tickets
**إنشاء تذكرة رجوع** — `POST /api/v1/tears/ticket/creat` — توكن موظف صيانة
```json
{
  "requestId": 12,
  "problemType": "STAGE_ROLLBACK",
  "priority": "IMPORTANT",
  "description": "تفاصيل إضافية",
  "targetStage": "INSPECTION_IN_PROGRESS",
  "rollbackReason": "تم اكتشاف مشكلة تستدعي إعادة فحص السيارة"
}
```
- بدون `targetStage` أو `rollbackReason` → رفض؛ مرحلة ليست قبل الحالية → رفض.

**قرار الأدمن** — `PUT /api/v1/tears/admin/tickets/{ticketId}/status` — توكن أدمن
```json
{ "status": "SOLVED", "accepted": true, "decisionNote": "تمت الموافقة على الرجوع" }
```
- تذكرة رجوع بدون `accepted` → رفض.

### Admin
**تعديل حالة الطلب إداريًا** — `PUT /api/v1/tears/admin/requests/{requestId}/status-override`
```json
{ "status": "INSPECTION_IN_PROGRESS", "reason": "رجوع للفحص بناءً على تذكرة الرجوع" }
```
- بتوكن عميل أو موظف → 403.

### Chat
`POST /api/v1/chat/send` — بتوكن
```json
{ "roomId": 1, "type": "TEXT", "message": "مرحبا" }
```

### Coupons
`POST /api/v1/tears/coupons/validate` — توكن عميل
```json
{ "couponCode": "TEST10", "serviceOption": "BODY_PAINT", "hydraulicTruck": false }
```
- بدون توكن → المفروض 401 (حاليًا 500 — #10).

---

## 6. جدول النتائج الكامل

| ID | Module | Method | Endpoint | Status | Result | Notes |
|---|---|---|---|---|---|---|
| P001 | Content | GET | `/api/v1/tears/content/terms` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P002 | Content | GET | `/api/v1/tears/content/terms-en` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P003 | Content | GET | `/api/v1/tears/content/privacy` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P004 | Content | GET | `/api/v1/tears/content/privacy-en` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P005 | Content | GET | `/api/v1/tears/content/privacy_policy_em` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P006 | Content | GET | `/api/v1/tears/content/privacy_policy_em_en` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P007 | Content | GET | `/api/v1/tears/content/faqs` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P008 | Content | GET | `/api/v1/tears/content/faqs-en` | 200 | PASS | محتوى عام بدون تسجيل دخول |
| P009 | Cars | GET | `/api/v1/tears/cars/brands` | 200 | PASS | قائمة العلامات العامة |
| P010 | Cars | GET | `/api/v1/tears/cars/brands/1/models` | 200 | PASS | موديلات علامة موجودة غالبًا |
| P011 | Cars | GET | `/api/v1/tears/cars/brands/999999/models` | 200 | PASS | علامة غير موجودة: المتوقع قائمة فارغة أو 404 |
| P012 | Cars | GET | `/api/v1/tears/cars/brands/abc/models` | 400 | PASS | معرّف غير رقمي |
| P013 | Cars | GET | `/api/v1/tears/cars/brands/search?keyword=toy` | 200 | PASS | بحث العلامات |
| P014 | Cars | GET | `/api/v1/tears/cars/brands/search` | 200 | PASS | بحث بدون كلمة |
| P015 | Cars | GET | `/api/v1/tears/cars/models/search?keyword=cam` | 500 | FAIL | بحث الموديلات |
| P016 | Car Services | GET | `/api/v1/tears/service-request/availability` | 500 | FAIL | التوفر العام بدون معاملات |
| P017 | Payments | GET | `/api/v1/tears/payment/success` | 200 | PASS | صفحة العودة بعد الدفع |
| P018 | Payments | GET | `/api/v1/tears/payment/cancel` | 200 | PASS | صفحة إلغاء الدفع |
| P019 | Home | GET | `/` | 200 | PASS | فحص عمل التطبيق |
| P020 | Cars | GET | `/api/v1/tears/cars/models/search?brandId=1&keyword=cam` | 200 | PASS | بحث موديلات مع brandId |
| P021 | Cars | GET | `/api/v1/tears/cars/models/search?brandId=abc` | 400 | PASS | brandId غير رقمي |
| P022 | Car Services | GET | `/api/v1/tears/service-request/availability?date=2026-12-20` | 200 | PASS | توفر بتاريخ صحيح |
| P023 | Car Services | GET | `/api/v1/tears/service-request/availability?date=20-12-2026` | 400 | PASS | تاريخ بصيغة خاطئة |
| P024 | Car Services | GET | `/api/v1/tears/service-request/availability?date=2020-01-01` | 200 | PASS | تاريخ في الماضي |
| P025 | Coupons | GET | `/api/v1/tears/coupons/all` | 200 | FAIL | قائمة كل الكوبونات بدون تسجيل دخول (يجب أن تُمنع) |
| P026 | Coupons | GET | `/api/v1/tears/coupons/admin/stats` | 200 | FAIL | إحصائيات أدمن بدون تسجيل دخول |
| P027 | Coupons | GET | `/api/v1/tears/coupons/admin/all` | 200 | FAIL | كوبونات الأدمن بدون تسجيل دخول |
| P028 | Coupons | GET | `/api/v1/tears/coupons/admin/search?search=a` | 200 | FAIL | بحث أدمن بدون تسجيل دخول |
| P029 | Coupons | GET | `/api/v1/tears/coupons/admin/customers` | 200 | FAIL | قائمة العملاء بدون تسجيل دخول |
| P030 | Coupons | GET | `/api/v1/tears/coupons/customer/coupons` | 500 | FAIL | كوبونات العميل بدون تسجيل دخول |
| N001 | admin/payment-settings | GET | `/admin/payment-settings/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N002 | chat | GET | `/api/v1/chat/my-rooms` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N003 | chat | GET | `/api/v1/chat/999999999/messages` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N004 | chat | GET | `/api/v1/chat/999999999/online` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N005 | chat | GET | `/api/v1/chat/999999999/room` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N006 | admin | GET | `/api/v1/tears/admin/requests/999999999/cycles` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N007 | admin | GET | `/api/v1/tears/admin/requests/999999999/details` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N008 | admin | GET | `/api/v1/tears/admin/requests/999999999/parts` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N009 | admin | GET | `/api/v1/tears/admin/requests/999999999/purchase` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N010 | admin | GET | `/api/v1/tears/admin/requests/999999999/reports` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N011 | admin | GET | `/api/v1/tears/admin/requests/999999999/reports/999999999/download` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N012 | admin | GET | `/api/v1/tears/admin/requests/999999999/reports/999999999/preview` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N013 | admin | GET | `/api/v1/tears/admin/tickets` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N014 | admin | GET | `/api/v1/tears/admin/tickets/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N015 | cars | GET | `/api/v1/tears/cars/details/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N016 | cars | GET | `/api/v1/tears/cars/my-car` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N017 | customer | GET | `/api/v1/tears/customer/requests/my` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N018 | customer | GET | `/api/v1/tears/customer/requests/reports` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N019 | customer | GET | `/api/v1/tears/customer/requests/reports/999999999/approval` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N020 | customer | GET | `/api/v1/tears/customer/requests/reports/999999999/download` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N021 | customer | GET | `/api/v1/tears/customer/requests/reports/999999999/preview` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N022 | customer | GET | `/api/v1/tears/customer/requests/requests/999999999/report` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N023 | customer | GET | `/api/v1/tears/customer/requests/requests/999999999/report/download` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N024 | customer | GET | `/api/v1/tears/customer/requests/warranty` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N025 | customer | GET | `/api/v1/tears/customer/requests/warranty/999999999/details` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N026 | customer | GET | `/api/v1/tears/customer/requests/999999999/approval` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N027 | customer | GET | `/api/v1/tears/customer/requests/999999999/approval/history` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N028 | customer | GET | `/api/v1/tears/customer/requests/999999999/approval/summary` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N029 | customer | GET | `/api/v1/tears/customer/requests/999999999/final-payment/preview` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N030 | customer | GET | `/api/v1/tears/customer/requests/999999999/timeline` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N031 | dashboard | GET | `/api/v1/tears/dashboard/all/employees` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N032 | dashboard | GET | `/api/v1/tears/dashboard/all/requests` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N033 | dashboard | GET | `/api/v1/tears/dashboard/contact` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N034 | dashboard | GET | `/api/v1/tears/dashboard/employees` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N035 | dashboard | GET | `/api/v1/tears/dashboard/employees/999999999/assigned-requests` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N036 | dashboard | GET | `/api/v1/tears/dashboard/employees/999999999/completed-requests` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N037 | dashboard | GET | `/api/v1/tears/dashboard/get` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N038 | dashboard | GET | `/api/v1/tears/dashboard/items` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N039 | dashboard | GET | `/api/v1/tears/dashboard/requests/search` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N040 | dashboard | GET | `/api/v1/tears/dashboard/requests/unassigned` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N041 | dashboard | GET | `/api/v1/tears/dashboard/statistics` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N042 | dashboard | GET | `/api/v1/tears/dashboard/stats` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N043 | employee | GET | `/api/v1/tears/employee/requests/details/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N044 | employee | GET | `/api/v1/tears/employee/requests/my/requests` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N045 | employee | GET | `/api/v1/tears/employee/requests/my/requests/count` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N046 | employee | GET | `/api/v1/tears/employee/requests/my/search` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N047 | employee | GET | `/api/v1/tears/employee/requests/reports/999999999/download` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N048 | employee | GET | `/api/v1/tears/employee/requests/reports/999999999/preview` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N049 | employee | GET | `/api/v1/tears/employee/requests/requests/count/all` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N050 | employee | GET | `/api/v1/tears/employee/requests/requests/search` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N051 | employee | GET | `/api/v1/tears/employee/requests/warranty/999999999/details` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N052 | employee | GET | `/api/v1/tears/employee/requests/warranty/999999999/timeline` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N053 | employee | GET | `/api/v1/tears/employee/requests/999999999/cycles` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N054 | employee | GET | `/api/v1/tears/employee/requests/999999999/get-parts` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N055 | employee | GET | `/api/v1/tears/employee/requests/999999999/parts/history` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N056 | employee | GET | `/api/v1/tears/employee/requests/999999999/parts/payment-status` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N057 | employee | GET | `/api/v1/tears/employee/requests/999999999/pricing-cycles` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N058 | employee | GET | `/api/v1/tears/employee/requests/999999999/pricing-employees` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N059 | employee | GET | `/api/v1/tears/employee/requests/999999999/pricing-summary` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N060 | employee | GET | `/api/v1/tears/employee/requests/999999999/purchase` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N061 | employee | GET | `/api/v1/tears/employee/requests/999999999/reports/history` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N062 | employee | GET | `/api/v1/tears/employee/requests/999999999/timeline` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N063 | employee | GET | `/api/v1/tears/employee/requests/999999999/report` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N064 | invoices | GET | `/api/v1/tears/invoices/request/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N065 | invoices | GET | `/api/v1/tears/invoices/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N066 | invoices | GET | `/api/v1/tears/invoices/999999999/download` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N067 | notifications | GET | `/api/v1/tears/notifications/admin/devices` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N068 | notifications | GET | `/api/v1/tears/notifications/my-notification` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N069 | notifications | GET | `/api/v1/tears/notifications/notification/999999999/request-summary` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N070 | payment | GET | `/api/v1/tears/payment/intent/999999999/result` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N071 | pricing | GET | `/api/v1/tears/pricing/my/requests` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N072 | pricing | GET | `/api/v1/tears/pricing/requests/999999999/details` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N073 | pricing | GET | `/api/v1/tears/pricing/requests/999999999/approval-report/download` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N074 | pricing | GET | `/api/v1/tears/pricing/requests/999999999/download_report` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N075 | pricing | GET | `/api/v1/tears/pricing/requests/999999999/purchase` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N076 | service-request | GET | `/api/v1/tears/service-request/availability/all` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N077 | service-request | GET | `/api/v1/tears/service-request/my` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N078 | service-request | GET | `/api/v1/tears/service-request/my-locations` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N079 | service-request | GET | `/api/v1/tears/service-request/my-request/details/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N080 | service-request | GET | `/api/v1/tears/service-request/my/current` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N081 | service-request | GET | `/api/v1/tears/service-request/my/past` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N082 | service-request | GET | `/api/v1/tears/service-request/services` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N083 | service-request | GET | `/api/v1/tears/service-request/warranty/999999999/images` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N084 | service-request | GET | `/api/v1/tears/service-request/999999999/received-image` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N085 | ticket | GET | `/api/v1/tears/ticket/details/999999999` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N086 | ticket | GET | `/api/v1/tears/ticket/my` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N087 | ticket | GET | `/api/v1/tears/ticket/search` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N088 | ticket | GET | `/api/v1/tears/ticket/support/all-ticket` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N089 | ticket | GET | `/api/v1/tears/ticket/support/count` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N090 | ticket | GET | `/api/v1/tears/ticket/support/employees` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N091 | ticket | GET | `/api/v1/tears/ticket/support/employees/search` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N092 | ticket | GET | `/api/v1/tears/ticket/support/tickets/search` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N093 | ticket | GET | `/api/v1/tears/ticket/ticket/999999999/room` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N094 | users | GET | `/api/v1/tears/users/customer/profile` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N095 | users | GET | `/api/v1/tears/users/employee/profile` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N096 | wallet | GET | `/api/v1/tears/wallet/me` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N097 | wallet | GET | `/api/v1/tears/wallet/transactions` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| N098 | api/vehicles | GET | `/api/vehicles/test-openai` | 403 | PASS | بدون توكن: يجب الرفض قبل الوصول للكود |
| J001 | JWT | GET | `/api/v1/tears/auth/me` | 200 | PASS | توكن غير صالح — auth/me مفتوح بالتصميم ويرجع GUEST |
| J002 | JWT | GET | `/api/v1/tears/users/customer/profile` | 401 | PASS | توكن غير صالح |
| J003 | JWT | GET | `/api/v1/tears/employee/requests/my/requests` | 401 | PASS | توكن غير صالح |
| J004 | JWT | GET | `/api/v1/tears/notifications/my-notification` | 401 | PASS | توكن غير صالح |
| J005 | JWT | GET | `/api/v1/tears/wallet/me` | 401 | PASS | توكن غير صالح |
| J006 | JWT | GET | `/api/v1/tears/admin/tickets` | 401 | PASS | توكن غير صالح |
| J007 | JWT | GET | `/api/v1/tears/auth/me` | 200 | PASS | توكن JWT مُزوّر (توقيع خاطئ) — auth/me مفتوح بالتصميم ويرجع GUEST |
| J008 | JWT | GET | `/api/v1/tears/auth/me` | 200 | PASS | ترويسة بدون Bearer — auth/me مفتوح بالتصميم ويرجع GUEST |
| J009 | JWT | GET | `/api/v1/tears/auth/me` | 200 | PASS | بدون توكن — auth/me مفتوح بالتصميم ويرجع GUEST |
| A001 | Authentication | POST | `/api/v1/tears/auth/refresh` | 401 | PASS | refresh token غير صالح |
| A002 | Authentication | POST | `/api/v1/tears/auth/refresh` | 401 | PASS | refresh بدون حقل |
| A003 | Authentication | POST | `/api/v1/tears/auth/employee/login` | 400 | PASS | حساب غير موجود |
| A004 | Authentication | POST | `/api/v1/tears/auth/employee/login` | 500 | FAIL | جسم فارغ |
| W001 | admin | DELETE | `/api/v1/tears/admin/requests/999999999/parts/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W002 | cars | DELETE | `/api/v1/tears/cars/delete/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W003 | employee | DELETE | `/api/v1/tears/employee/requests/999999999/parts/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W004 | employee | DELETE | `/api/v1/tears/employee/requests/999999999/receive/images/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W005 | location | DELETE | `/api/v1/tears/location/delete/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W006 | notifications | DELETE | `/api/v1/tears/notifications/notifications/device` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W007 | cars | PATCH | `/api/v1/tears/cars/update/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W008 | employee | PATCH | `/api/v1/tears/employee/requests/warranty/999999999/status` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W009 | location | PATCH | `/api/v1/tears/location/locations/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W010 | service-request | PATCH | `/api/v1/tears/service-request/update/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W011 | users | PATCH | `/api/v1/tears/users/customer/update` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W012 | users | PATCH | `/api/v1/tears/users/employee/update` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W013 | admin/payment-settings | POST | `/admin/payment-settings/save` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W014 | chat | POST | `/api/v1/chat/direct/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W015 | chat | POST | `/api/v1/chat/send` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W016 | chat | POST | `/api/v1/chat/upload` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W017 | admin | POST | `/api/v1/tears/admin/assignments/test/999999999/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W018 | admin | POST | `/api/v1/tears/admin/assignments/999999999/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W019 | admin | POST | `/api/v1/tears/admin/requests/999999999/parts` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W020 | admin | POST | `/api/v1/tears/admin/requests/999999999/reports/send` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W021 | cars | POST | `/api/v1/tears/cars/extract-owner` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W022 | cars | POST | `/api/v1/tears/cars/register/auto` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W023 | cars | POST | `/api/v1/tears/cars/register/manual` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W024 | customer | POST | `/api/v1/tears/customer/requests/999999999/final-payment` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W025 | customer | POST | `/api/v1/tears/customer/requests/999999999/final-payment/discount-preview` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W026 | customer | POST | `/api/v1/tears/customer/requests/999999999/final-payment/999999999/cancel` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W027 | customer | POST | `/api/v1/tears/customer/requests/999999999/warranty` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W028 | dashboard | POST | `/api/v1/tears/dashboard/admin/add/employee` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W029 | dashboard | POST | `/api/v1/tears/dashboard/admin/assign` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W030 | dashboard | POST | `/api/v1/tears/dashboard/admin/migrate-legacy-rooms` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W031 | dashboard | POST | `/api/v1/tears/dashboard/assign` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W032 | employee | POST | `/api/v1/tears/employee/requests/warranty/999999999/receive` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W033 | employee | POST | `/api/v1/tears/employee/requests/999999999/add-parts` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W034 | employee | POST | `/api/v1/tears/employee/requests/999999999/assign-pricing-employee` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W035 | employee | POST | `/api/v1/tears/employee/requests/999999999/purchase/send` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W036 | employee | POST | `/api/v1/tears/employee/requests/999999999/receive` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W037 | employee | POST | `/api/v1/tears/employee/requests/999999999/receive/complete` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W038 | employee | POST | `/api/v1/tears/employee/requests/999999999/receive/images` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W039 | employee | POST | `/api/v1/tears/employee/requests/999999999/repair-invoices` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W040 | employee | POST | `/api/v1/tears/employee/requests/999999999/reports` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W041 | employee | POST | `/api/v1/tears/employee/requests/999999999/reports/send` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W042 | employee | POST | `/api/v1/tears/employee/requests/999999999/send-to-pricing` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W043 | location | POST | `/api/v1/tears/location/add` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W044 | notifications | POST | `/api/v1/tears/notifications/device` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W045 | payment | POST | `/api/v1/tears/payment/checkout` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W046 | payment | POST | `/api/v1/tears/payment/mobile/confirm` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W047 | payment | POST | `/api/v1/tears/payment/mobile/final/confirm` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W048 | payment | POST | `/api/v1/tears/payment/mobile/final/prepare/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W049 | payment | POST | `/api/v1/tears/payment/mobile/prepare` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W050 | payment | POST | `/api/v1/tears/payment/requests/999999999/final-payment` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W051 | payment | POST | `/api/v1/tears/payment/wallet/pay-request` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W052 | pricing | POST | `/api/v1/tears/pricing/requests/999999999/purchase/invoices` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W053 | service-request | POST | `/api/v1/tears/service-request/cancel/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W054 | service-request | POST | `/api/v1/tears/service-request/create` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W055 | service-request | POST | `/api/v1/tears/service-request/preview` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W056 | service-request | POST | `/api/v1/tears/service-request/review/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W057 | ticket | POST | `/api/v1/tears/ticket/creat` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W058 | users | POST | `/api/v1/tears/users/change-phone/confirm` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W059 | users | POST | `/api/v1/tears/users/change-phone/request` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W060 | users | POST | `/api/v1/tears/users/notifications` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W061 | wallet | POST | `/api/v1/tears/wallet/deposit/test` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W062 | wallet | POST | `/api/v1/tears/wallet/final/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W063 | wallet | POST | `/api/v1/tears/wallet/initial` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W064 | wallet | POST | `/api/v1/tears/wallet/topup/mobile/confirm` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W065 | wallet | POST | `/api/v1/tears/wallet/topup/mobile/prepare` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W066 | api/vehicles | POST | `/api/vehicles/extract-istimara` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W067 | chat | PUT | `/api/v1/chat/999999999/read` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W068 | admin | PUT | `/api/v1/tears/admin/assignments/999999999/pricing-employee` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W069 | admin | PUT | `/api/v1/tears/admin/assignments/999999999/technician` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W070 | admin | PUT | `/api/v1/tears/admin/requests/999999999/parts/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W071 | admin | PUT | `/api/v1/tears/admin/requests/999999999/status-override` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W072 | admin | PUT | `/api/v1/tears/admin/tickets/999999999/status` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W073 | customer | PUT | `/api/v1/tears/customer/requests/999999999/delivery` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W074 | customer | PUT | `/api/v1/tears/customer/requests/999999999/modify` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W075 | customer | PUT | `/api/v1/tears/customer/requests/999999999/reject` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W076 | customer | PUT | `/api/v1/tears/customer/requests/999999999/reports/999999999/parts/decisions` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W077 | customer | PUT | `/api/v1/tears/customer/requests/999999999/reports/999999999/parts/999999999/decision` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W078 | dashboard | PUT | `/api/v1/tears/dashboard/admin/employees/999999999/deactivate` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W079 | dashboard | PUT | `/api/v1/tears/dashboard/admin/reset-password` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W080 | employee | PUT | `/api/v1/tears/employee/requests/999999999/parts/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W081 | employee | PUT | `/api/v1/tears/employee/requests/999999999/pricing-employee` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W082 | employee | PUT | `/api/v1/tears/employee/requests/999999999/status` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W083 | employee | PUT | `/api/v1/tears/employee/requests/999999999/send-to-customer` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W084 | notifications | PUT | `/api/v1/tears/notifications/notification/999999999/read` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W085 | notifications | PUT | `/api/v1/tears/notifications/read-all` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W086 | pricing | PUT | `/api/v1/tears/pricing/requests/999999999/finish-pricing` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W087 | pricing | PUT | `/api/v1/tears/pricing/requests/999999999/prising` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W088 | pricing | PUT | `/api/v1/tears/pricing/requests/999999999/purchase/complete` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W089 | pricing | PUT | `/api/v1/tears/pricing/requests/999999999/start` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W090 | ticket | PUT | `/api/v1/tears/ticket/update/999999999/status` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W091 | ticket | PUT | `/api/v1/tears/ticket/warranty/999999999/approve` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W092 | ticket | PUT | `/api/v1/tears/ticket/warranty/999999999/reject` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |
| W093 | users | PUT | `/api/v1/tears/users/dev/make-admin/999999999` | 403 | PASS | بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود |

---

## 7. تفاصيل كل اختبار (الرابط، الجسم، الحالة، الرد)

> الردود مقصوصة لأول 400 حرف. ردود P025 وP027–P029 حُذفت لاحتوائها بيانات حقيقية.

### P001 — Content — GET /api/v1/tears/content/terms
- URL: `http://127.0.0.1:9090/api/v1/tears/content/terms`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-04-20T00:00:00Z","title":"الشروط والأحكام","intro":"تمثل هذه الوثيقة اتفاقًا ملزمًا بين المستخدم وتطبيق ترس، وتنظم آلية استخدام الخدمات المتاحة عبر التطبيق.","sections":[{"id":"1","title":"الخدمات المتاحة","items":[{"text":"يقدم تطبيق تر`

### P002 — Content — GET /api/v1/tears/content/terms-en
- URL: `http://127.0.0.1:9090/api/v1/tears/content/terms-en`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-04-20T00:00:00Z","title":"Terms and Conditions","intro":"This document represents a binding agreement between the user and the Teras application, and governs the use of the services provided through the application.","sections":[{"id":1,"title":"Available Services","items":[{"text":"The Teras application provides the following services:","type":"plain"},{"text":`

### P003 — Content — GET /api/v1/tears/content/privacy
- URL: `http://127.0.0.1:9090/api/v1/tears/content/privacy`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-04-27T00:00:00Z","title":"سياسة الخصوصية","intro":"في ترس نلتزم بحماية خصوصية المستخدمين، ونعمل على جمع البيانات واستخدامها فقط للأغراض المرتبطة بتقديم خدماتنا بشكل آمن وفعال.","sections":[{"id":"1","title":"البيانات التي نقوم ب�`

### P004 — Content — GET /api/v1/tears/content/privacy-en
- URL: `http://127.0.0.1:9090/api/v1/tears/content/privacy-en`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-04-27T00:00:00Z","title":"Privacy Policy","intro":"In Ters, we are committed to protecting users’ privacy. We collect and use data only for purposes related to delivering our services in a safe and efficient manner.","sections":[{"id":"1","title":"Data We Collect","subsections":[{"id":"1.1","title":"Personal Information","items":[{"text":"Name","type":"bullet"`

### P005 — Content — GET /api/v1/tears/content/privacy_policy_em
- URL: `http://127.0.0.1:9090/api/v1/tears/content/privacy_policy_em`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-06-01T00:00:00Z","title":"سياسة الخصوصية واستخدام تطبيق موظفي ترس","intro":"مرحبًا بك في تطبيق موظفي ترس. تم تطوير هذا التطبيق لاستخدامه من قبل الموظفين والمندوبين والفنيين المعتمدين لدى ترس فقط. باستخدام التطبيق فإ`

### P006 — Content — GET /api/v1/tears/content/privacy_policy_em_en
- URL: `http://127.0.0.1:9090/api/v1/tears/content/privacy_policy_em_en`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-06-30T00:00:00Z","title":"Privacy and Usage Policy for Tears Employees App","intro":"Welcome to the Tears Employees App. This application has been developed for use exclusively by authorized Tears employees, representatives, and technicians. By using the application, you agree to comply with this policy.","sections":[{"id":"1","title":"Information We Collect","i`

### P007 — Content — GET /api/v1/tears/content/faqs
- URL: `http://127.0.0.1:9090/api/v1/tears/content/faqs`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-04-20T00:00:00Z","title":"الأسئلة المتكررة","faqs":[{"id":1,"question":"ما هي الخدمات التي يقدمها تطبيق ترس حالياً؟","answers":[{"type":"number","items":[{"text":"الفحص الإلكتروني في موقع العميل."},{"text":"خدمات الصيانة المتنقلة."},{"text":"خدمات السمكر�`

### P008 — Content — GET /api/v1/tears/content/faqs-en
- URL: `http://127.0.0.1:9090/api/v1/tears/content/faqs-en`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: محتوى عام بدون تسجيل دخول
- Response: `{"version":"1.0","updated_at":"2026-04-20T00:00:00Z","title":"Frequently Asked Questions","faqs":[{"id":1,"question":"What services does the Ters app currently provide?","answers":[{"type":"number","items":[{"text":"Electronic vehicle inspection at the customer’s location."},{"text":"Mobile maintenance services."},{"text":"Body repair and paint services."}]}]},{"id":2,"question":"Are service fee`

### P009 — Cars — GET /api/v1/tears/cars/brands
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/brands`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: قائمة العلامات العامة
- Response: `[{"id":1,"name":"Toyota","nameAr":"تويوتا","logoPath":"/brands/toyota.png"},{"id":2,"name":"Hyundai","nameAr":"هونداي","logoPath":"/brands/hyundai.png"},{"id":3,"name":"Honda","nameAr":"هواندا","logoPath":"/brands/honda.png"},{"id":4,"name":"Ford","nameAr":"فورد","logoPath":"/brands/ford.png"},{"id":5,"name":"Cadillac","nameAr":"كاديلاك","logoPath":"/brands/cadillac.pn`

### P010 — Cars — GET /api/v1/tears/cars/brands/1/models
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/brands/1/models`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: موديلات علامة موجودة غالبًا
- Response: `[{"id":1,"nameAr":"كامري","name":"Camry"},{"id":2,"nameAr":"كورولا","name":"Corolla"},{"id":3,"nameAr":"يارس","name":"Yaris"},{"id":4,"nameAr":"أفالون","name":"Avalon"},{"id":5,"nameAr":"هايلكس","name":"Hilux"}]`

### P011 — Cars — GET /api/v1/tears/cars/brands/999999/models
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/brands/999999/models`
- Status: **200** (المتوقع: 200|404|400) → **PASS**
- ملاحظة: علامة غير موجودة: المتوقع قائمة فارغة أو 404
- Response: `[]`

### P012 — Cars — GET /api/v1/tears/cars/brands/abc/models
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/brands/abc/models`
- Status: **400** (المتوقع: 400) → **PASS**
- ملاحظة: معرّف غير رقمي
- Response: `{"success":false,"message":"❌ Invalid parameter type: brandId"}`

### P013 — Cars — GET /api/v1/tears/cars/brands/search?keyword=toy
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/brands/search?keyword=toy`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: بحث العلامات
- Response: `[{"id":1,"name":"Toyota","nameAr":"تويوتا","logoPath":"/brands/toyota.png"}]`

### P014 — Cars — GET /api/v1/tears/cars/brands/search
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/brands/search`
- Status: **200** (المتوقع: 200|400) → **PASS**
- ملاحظة: بحث بدون كلمة
- Response: `[{"id":35,"name":"Audi","nameAr":"أودي","logoPath":"/brands/audi.png"},{"id":7,"name":"BMW","nameAr":"بي إم دبليو","logoPath":"/brands/bmw.png"},{"id":24,"name":"BYD","nameAr":"بي واي دي","logoPath":"/brands/byd.png"},{"id":22,"name":"Bentley","nameAr":"بنتلي","logoPath":"/brands/bentley.png"},{"id":5,"name":"Cadillac","nameAr":"كاديلاك","logoPath":"/brands/cadillac`

### P015 — Cars — GET /api/v1/tears/cars/models/search?keyword=cam
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/models/search?keyword=cam`
- Status: **500** (المتوقع: 200|400) → **FAIL**
- ملاحظة: بحث الموديلات
- Response: `{"success":false,"message":"Required request parameter 'brandId' for method parameter type Integer is not present"}`

### P016 — Car Services — GET /api/v1/tears/service-request/availability
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/availability`
- Status: **500** (المتوقع: 200|400) → **FAIL**
- ملاحظة: التوفر العام بدون معاملات
- Response: `{"success":false,"message":"Required request parameter 'date' for method parameter type LocalDate is not present"}`

### P017 — Payments — GET /api/v1/tears/payment/success
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/success`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: صفحة العودة بعد الدفع
- Response: `Payment success. You can close this page.`

### P018 — Payments — GET /api/v1/tears/payment/cancel
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/cancel`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: صفحة إلغاء الدفع
- Response: `Payment cancelled.`

### P019 — Home — GET /
- URL: `http://127.0.0.1:9090/`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: فحص عمل التطبيق
- Response: `Tears app is running!`

### P020 — Cars — GET /api/v1/tears/cars/models/search?brandId=1&keyword=cam
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/models/search?brandId=1&keyword=cam`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: بحث موديلات مع brandId
- Response: `[{"id":1,"nameAr":"كامري","name":"Camry"}]`

### P021 — Cars — GET /api/v1/tears/cars/models/search?brandId=abc
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/models/search?brandId=abc`
- Status: **400** (المتوقع: 400) → **PASS**
- ملاحظة: brandId غير رقمي
- Response: `{"success":false,"message":"❌ Invalid parameter type: brandId"}`

### P022 — Car Services — GET /api/v1/tears/service-request/availability?date=2026-12-20
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/availability?date=2026-12-20`
- Status: **200** (المتوقع: 200) → **PASS**
- ملاحظة: توفر بتاريخ صحيح
- Response: `{"date":"2026-12-20","slots":[{"time":"08:00:00","status":"AVAILABLE"},{"time":"09:00:00","status":"AVAILABLE"},{"time":"10:00:00","status":"AVAILABLE"},{"time":"11:00:00","status":"AVAILABLE"},{"time":"12:00:00","status":"AVAILABLE"},{"time":"16:00:00","status":"AVAILABLE"},{"time":"17:00:00","status":"AVAILABLE"},{"time":"18:00:00","status":"AVAILABLE"},{"time":"19:00:00","status":"AVAILABLE"}],`

### P023 — Car Services — GET /api/v1/tears/service-request/availability?date=20-12-2026
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/availability?date=20-12-2026`
- Status: **400** (المتوقع: 400) → **PASS**
- ملاحظة: تاريخ بصيغة خاطئة
- Response: `{"success":false,"message":"❌ Invalid parameter type: date"}`

### P024 — Car Services — GET /api/v1/tears/service-request/availability?date=2020-01-01
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/availability?date=2020-01-01`
- Status: **200** (المتوقع: 200|400) → **PASS**
- ملاحظة: تاريخ في الماضي
- Response: `{"date":"2020-01-01","slots":[{"time":"08:00:00","status":"AVAILABLE"},{"time":"09:00:00","status":"AVAILABLE"},{"time":"10:00:00","status":"AVAILABLE"},{"time":"11:00:00","status":"AVAILABLE"},{"time":"12:00:00","status":"AVAILABLE"},{"time":"16:00:00","status":"AVAILABLE"},{"time":"17:00:00","status":"AVAILABLE"},{"time":"18:00:00","status":"AVAILABLE"},{"time":"19:00:00","status":"AVAILABLE"}],`

### P025 — Coupons — GET /api/v1/tears/coupons/all
- URL: `http://127.0.0.1:9090/api/v1/tears/coupons/all`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: قائمة كل الكوبونات بدون تسجيل دخول (يجب أن تُمنع)
- Response: `[محذوف: يحتوي بيانات كوبونات/عملاء حقيقية]`

### P026 — Coupons — GET /api/v1/tears/coupons/admin/stats
- URL: `http://127.0.0.1:9090/api/v1/tears/coupons/admin/stats`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: إحصائيات أدمن بدون تسجيل دخول
- Response: `{"success":true,"message":"تم جلب إحصائيات الكوبونات","data":{"totalCoupons":12,"activeCoupons":11,"expiringSoon":0}}`

### P027 — Coupons — GET /api/v1/tears/coupons/admin/all
- URL: `http://127.0.0.1:9090/api/v1/tears/coupons/admin/all`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: كوبونات الأدمن بدون تسجيل دخول
- Response: `[محذوف: يحتوي بيانات كوبونات/عملاء حقيقية]`

### P028 — Coupons — GET /api/v1/tears/coupons/admin/search?search=a
- URL: `http://127.0.0.1:9090/api/v1/tears/coupons/admin/search?search=a`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: بحث أدمن بدون تسجيل دخول
- Response: `[محذوف: يحتوي بيانات كوبونات/عملاء حقيقية]`

### P029 — Coupons — GET /api/v1/tears/coupons/admin/customers
- URL: `http://127.0.0.1:9090/api/v1/tears/coupons/admin/customers`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: قائمة العملاء بدون تسجيل دخول
- Response: `[محذوف: يحتوي بيانات كوبونات/عملاء حقيقية]`

### P030 — Coupons — GET /api/v1/tears/coupons/customer/coupons
- URL: `http://127.0.0.1:9090/api/v1/tears/coupons/customer/coupons`
- Status: **500** (المتوقع: 401|403) → **FAIL**
- ملاحظة: كوبونات العميل بدون تسجيل دخول
- Response: `{"success":false,"message":"Cannot invoke \"org.example.tears.Model.User.getCustomer()\" because \"user\" is null"}`

### N001 — admin/payment-settings — GET /admin/payment-settings/999999999
- URL: `http://127.0.0.1:9090/admin/payment-settings/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N002 — chat — GET /api/v1/chat/my-rooms
- URL: `http://127.0.0.1:9090/api/v1/chat/my-rooms`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N003 — chat — GET /api/v1/chat/999999999/messages
- URL: `http://127.0.0.1:9090/api/v1/chat/999999999/messages`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N004 — chat — GET /api/v1/chat/999999999/online
- URL: `http://127.0.0.1:9090/api/v1/chat/999999999/online`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N005 — chat — GET /api/v1/chat/999999999/room
- URL: `http://127.0.0.1:9090/api/v1/chat/999999999/room`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N006 — admin — GET /api/v1/tears/admin/requests/999999999/cycles
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/cycles`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N007 — admin — GET /api/v1/tears/admin/requests/999999999/details
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/details`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N008 — admin — GET /api/v1/tears/admin/requests/999999999/parts
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/parts`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N009 — admin — GET /api/v1/tears/admin/requests/999999999/purchase
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/purchase`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N010 — admin — GET /api/v1/tears/admin/requests/999999999/reports
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/reports`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N011 — admin — GET /api/v1/tears/admin/requests/999999999/reports/999999999/download
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/reports/999999999/download`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N012 — admin — GET /api/v1/tears/admin/requests/999999999/reports/999999999/preview
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/reports/999999999/preview`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N013 — admin — GET /api/v1/tears/admin/tickets
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/tickets`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N014 — admin — GET /api/v1/tears/admin/tickets/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/tickets/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N015 — cars — GET /api/v1/tears/cars/details/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/details/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N016 — cars — GET /api/v1/tears/cars/my-car
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/my-car`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N017 — customer — GET /api/v1/tears/customer/requests/my
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/my`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N018 — customer — GET /api/v1/tears/customer/requests/reports
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/reports`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N019 — customer — GET /api/v1/tears/customer/requests/reports/999999999/approval
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/reports/999999999/approval`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N020 — customer — GET /api/v1/tears/customer/requests/reports/999999999/download
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/reports/999999999/download`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N021 — customer — GET /api/v1/tears/customer/requests/reports/999999999/preview
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/reports/999999999/preview`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N022 — customer — GET /api/v1/tears/customer/requests/requests/999999999/report
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/requests/999999999/report`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N023 — customer — GET /api/v1/tears/customer/requests/requests/999999999/report/download
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/requests/999999999/report/download`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N024 — customer — GET /api/v1/tears/customer/requests/warranty
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/warranty`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N025 — customer — GET /api/v1/tears/customer/requests/warranty/999999999/details
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/warranty/999999999/details`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N026 — customer — GET /api/v1/tears/customer/requests/999999999/approval
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/approval`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N027 — customer — GET /api/v1/tears/customer/requests/999999999/approval/history
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/approval/history`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N028 — customer — GET /api/v1/tears/customer/requests/999999999/approval/summary
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/approval/summary`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N029 — customer — GET /api/v1/tears/customer/requests/999999999/final-payment/preview
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/final-payment/preview`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N030 — customer — GET /api/v1/tears/customer/requests/999999999/timeline
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/timeline`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N031 — dashboard — GET /api/v1/tears/dashboard/all/employees
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/all/employees`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N032 — dashboard — GET /api/v1/tears/dashboard/all/requests
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/all/requests`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N033 — dashboard — GET /api/v1/tears/dashboard/contact
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/contact`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N034 — dashboard — GET /api/v1/tears/dashboard/employees
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/employees`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N035 — dashboard — GET /api/v1/tears/dashboard/employees/999999999/assigned-requests
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/employees/999999999/assigned-requests`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N036 — dashboard — GET /api/v1/tears/dashboard/employees/999999999/completed-requests
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/employees/999999999/completed-requests`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N037 — dashboard — GET /api/v1/tears/dashboard/get
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/get`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N038 — dashboard — GET /api/v1/tears/dashboard/items
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/items`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N039 — dashboard — GET /api/v1/tears/dashboard/requests/search
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/requests/search`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N040 — dashboard — GET /api/v1/tears/dashboard/requests/unassigned
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/requests/unassigned`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N041 — dashboard — GET /api/v1/tears/dashboard/statistics
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/statistics`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N042 — dashboard — GET /api/v1/tears/dashboard/stats
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/stats`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N043 — employee — GET /api/v1/tears/employee/requests/details/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/details/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N044 — employee — GET /api/v1/tears/employee/requests/my/requests
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/my/requests`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N045 — employee — GET /api/v1/tears/employee/requests/my/requests/count
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/my/requests/count`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N046 — employee — GET /api/v1/tears/employee/requests/my/search
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/my/search`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N047 — employee — GET /api/v1/tears/employee/requests/reports/999999999/download
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/reports/999999999/download`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N048 — employee — GET /api/v1/tears/employee/requests/reports/999999999/preview
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/reports/999999999/preview`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N049 — employee — GET /api/v1/tears/employee/requests/requests/count/all
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/requests/count/all`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N050 — employee — GET /api/v1/tears/employee/requests/requests/search
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/requests/search`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N051 — employee — GET /api/v1/tears/employee/requests/warranty/999999999/details
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/warranty/999999999/details`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N052 — employee — GET /api/v1/tears/employee/requests/warranty/999999999/timeline
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/warranty/999999999/timeline`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N053 — employee — GET /api/v1/tears/employee/requests/999999999/cycles
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/cycles`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N054 — employee — GET /api/v1/tears/employee/requests/999999999/get-parts
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/get-parts`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N055 — employee — GET /api/v1/tears/employee/requests/999999999/parts/history
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/parts/history`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N056 — employee — GET /api/v1/tears/employee/requests/999999999/parts/payment-status
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/parts/payment-status`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N057 — employee — GET /api/v1/tears/employee/requests/999999999/pricing-cycles
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/pricing-cycles`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N058 — employee — GET /api/v1/tears/employee/requests/999999999/pricing-employees
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/pricing-employees`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N059 — employee — GET /api/v1/tears/employee/requests/999999999/pricing-summary
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/pricing-summary`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N060 — employee — GET /api/v1/tears/employee/requests/999999999/purchase
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/purchase`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N061 — employee — GET /api/v1/tears/employee/requests/999999999/reports/history
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/reports/history`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N062 — employee — GET /api/v1/tears/employee/requests/999999999/timeline
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/timeline`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N063 — employee — GET /api/v1/tears/employee/requests/999999999/report
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/report`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N064 — invoices — GET /api/v1/tears/invoices/request/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/invoices/request/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N065 — invoices — GET /api/v1/tears/invoices/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/invoices/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N066 — invoices — GET /api/v1/tears/invoices/999999999/download
- URL: `http://127.0.0.1:9090/api/v1/tears/invoices/999999999/download`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N067 — notifications — GET /api/v1/tears/notifications/admin/devices
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/admin/devices`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N068 — notifications — GET /api/v1/tears/notifications/my-notification
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/my-notification`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N069 — notifications — GET /api/v1/tears/notifications/notification/999999999/request-summary
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/notification/999999999/request-summary`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N070 — payment — GET /api/v1/tears/payment/intent/999999999/result
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/intent/999999999/result`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N071 — pricing — GET /api/v1/tears/pricing/my/requests
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/my/requests`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N072 — pricing — GET /api/v1/tears/pricing/requests/999999999/details
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/details`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N073 — pricing — GET /api/v1/tears/pricing/requests/999999999/approval-report/download
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/approval-report/download`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N074 — pricing — GET /api/v1/tears/pricing/requests/999999999/download_report
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/download_report`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N075 — pricing — GET /api/v1/tears/pricing/requests/999999999/purchase
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/purchase`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N076 — service-request — GET /api/v1/tears/service-request/availability/all
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/availability/all`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N077 — service-request — GET /api/v1/tears/service-request/my
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/my`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N078 — service-request — GET /api/v1/tears/service-request/my-locations
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/my-locations`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N079 — service-request — GET /api/v1/tears/service-request/my-request/details/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/my-request/details/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N080 — service-request — GET /api/v1/tears/service-request/my/current
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/my/current`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N081 — service-request — GET /api/v1/tears/service-request/my/past
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/my/past`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N082 — service-request — GET /api/v1/tears/service-request/services
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/services`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N083 — service-request — GET /api/v1/tears/service-request/warranty/999999999/images
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/warranty/999999999/images`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N084 — service-request — GET /api/v1/tears/service-request/999999999/received-image
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/999999999/received-image`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N085 — ticket — GET /api/v1/tears/ticket/details/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/details/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N086 — ticket — GET /api/v1/tears/ticket/my
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/my`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N087 — ticket — GET /api/v1/tears/ticket/search
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/search`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N088 — ticket — GET /api/v1/tears/ticket/support/all-ticket
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/support/all-ticket`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N089 — ticket — GET /api/v1/tears/ticket/support/count
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/support/count`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N090 — ticket — GET /api/v1/tears/ticket/support/employees
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/support/employees`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N091 — ticket — GET /api/v1/tears/ticket/support/employees/search
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/support/employees/search`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N092 — ticket — GET /api/v1/tears/ticket/support/tickets/search
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/support/tickets/search`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N093 — ticket — GET /api/v1/tears/ticket/ticket/999999999/room
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/ticket/999999999/room`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N094 — users — GET /api/v1/tears/users/customer/profile
- URL: `http://127.0.0.1:9090/api/v1/tears/users/customer/profile`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N095 — users — GET /api/v1/tears/users/employee/profile
- URL: `http://127.0.0.1:9090/api/v1/tears/users/employee/profile`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N096 — wallet — GET /api/v1/tears/wallet/me
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/me`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N097 — wallet — GET /api/v1/tears/wallet/transactions
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/transactions`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### N098 — api/vehicles — GET /api/vehicles/test-openai
- URL: `http://127.0.0.1:9090/api/vehicles/test-openai`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن: يجب الرفض قبل الوصول للكود
- Response: ``

### J001 — JWT — GET /api/v1/tears/auth/me
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/me`
- Auth: `Authorization: Bearer invalid....`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: توكن غير صالح
- Response: `{"success":false,"data":{"authenticated":false,"userId":null,"empId":null,"custmId":null,"name":null,"role":"GUEST"}}`

### J002 — JWT — GET /api/v1/tears/users/customer/profile
- URL: `http://127.0.0.1:9090/api/v1/tears/users/customer/profile`
- Auth: `Authorization: Bearer invalid....`
- Status: **401** (المتوقع: 401|403) → **PASS**
- ملاحظة: توكن غير صالح
- Response: `{   "success": false,   "error": "ACCESS_TOKEN_INVALID" } `

### J003 — JWT — GET /api/v1/tears/employee/requests/my/requests
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/my/requests`
- Auth: `Authorization: Bearer invalid....`
- Status: **401** (المتوقع: 401|403) → **PASS**
- ملاحظة: توكن غير صالح
- Response: `{   "success": false,   "error": "ACCESS_TOKEN_INVALID" } `

### J004 — JWT — GET /api/v1/tears/notifications/my-notification
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/my-notification`
- Auth: `Authorization: Bearer invalid....`
- Status: **401** (المتوقع: 401|403) → **PASS**
- ملاحظة: توكن غير صالح
- Response: `{   "success": false,   "error": "ACCESS_TOKEN_INVALID" } `

### J005 — JWT — GET /api/v1/tears/wallet/me
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/me`
- Auth: `Authorization: Bearer invalid....`
- Status: **401** (المتوقع: 401|403) → **PASS**
- ملاحظة: توكن غير صالح
- Response: `{   "success": false,   "error": "ACCESS_TOKEN_INVALID" } `

### J006 — JWT — GET /api/v1/tears/admin/tickets
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/tickets`
- Auth: `Authorization: Bearer invalid....`
- Status: **401** (المتوقع: 401|403) → **PASS**
- ملاحظة: توكن غير صالح
- Response: `{   "success": false,   "error": "ACCESS_TOKEN_INVALID" } `

### J007 — JWT — GET /api/v1/tears/auth/me
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/me`
- Auth: `Authorization: Bearer eyJhbGci...`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: توكن JWT مُزوّر (توقيع خاطئ)
- Response: `{"success":false,"data":{"authenticated":false,"userId":null,"empId":null,"custmId":null,"name":null,"role":"GUEST"}}`

### J008 — JWT — GET /api/v1/tears/auth/me
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/me`
- Auth: `Authorization: invalid...`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: ترويسة بدون Bearer
- Response: `{"success":false,"data":{"authenticated":false,"userId":null,"empId":null,"custmId":null,"name":null,"role":"GUEST"}}`

### J009 — JWT — GET /api/v1/tears/auth/me
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/me`
- Status: **200** (المتوقع: 401|403) → **FAIL**
- ملاحظة: بدون توكن
- Response: `{"success":false,"data":{"authenticated":false,"userId":null,"empId":null,"custmId":null,"name":null,"role":"GUEST"}}`

### A001 — Authentication — POST /api/v1/tears/auth/refresh
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/refresh`
- Body: `{"refreshToken":"not-a-real-token"}`
- Status: **401** (المتوقع: 400|401|403) → **PASS**
- ملاحظة: refresh token غير صالح
- Response: `{"success":false,"message":"REFRESH_TOKEN_INVALID"}`

### A002 — Authentication — POST /api/v1/tears/auth/refresh
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/refresh`
- Body: `{}`
- Status: **401** (المتوقع: 400|401|403) → **PASS**
- ملاحظة: refresh بدون حقل
- Response: `{"success":false,"message":"REFRESH_TOKEN_INVALID"}`

### A003 — Authentication — POST /api/v1/tears/auth/employee/login
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/employee/login`
- Body: `{"email":"no-such-user@example.invalid","password":"WrongPass123!"}`
- Status: **400** (المتوقع: 400|401|403) → **PASS**
- ملاحظة: حساب غير موجود
- Response: `{"success":false,"message":"بيانات الدخول غير صحيحة"}`

### A004 — Authentication — POST /api/v1/tears/auth/employee/login
- URL: `http://127.0.0.1:9090/api/v1/tears/auth/employee/login`
- Body: `{}`
- Status: **500** (المتوقع: 400) → **FAIL**
- ملاحظة: جسم فارغ
- Response: `{"success":false,"message":"Query did not return a unique result: 24 results were returned"}`

### W001 — admin — DELETE /api/v1/tears/admin/requests/999999999/parts/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/parts/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W002 — cars — DELETE /api/v1/tears/cars/delete/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/delete/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W003 — employee — DELETE /api/v1/tears/employee/requests/999999999/parts/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/parts/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W004 — employee — DELETE /api/v1/tears/employee/requests/999999999/receive/images/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/receive/images/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W005 — location — DELETE /api/v1/tears/location/delete/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/location/delete/999999999`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W006 — notifications — DELETE /api/v1/tears/notifications/notifications/device
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/notifications/device`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W007 — cars — PATCH /api/v1/tears/cars/update/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/update/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W008 — employee — PATCH /api/v1/tears/employee/requests/warranty/999999999/status
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/warranty/999999999/status`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W009 — location — PATCH /api/v1/tears/location/locations/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/location/locations/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W010 — service-request — PATCH /api/v1/tears/service-request/update/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/update/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W011 — users — PATCH /api/v1/tears/users/customer/update
- URL: `http://127.0.0.1:9090/api/v1/tears/users/customer/update`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W012 — users — PATCH /api/v1/tears/users/employee/update
- URL: `http://127.0.0.1:9090/api/v1/tears/users/employee/update`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W013 — admin/payment-settings — POST /admin/payment-settings/save
- URL: `http://127.0.0.1:9090/admin/payment-settings/save`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W014 — chat — POST /api/v1/chat/direct/999999999
- URL: `http://127.0.0.1:9090/api/v1/chat/direct/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W015 — chat — POST /api/v1/chat/send
- URL: `http://127.0.0.1:9090/api/v1/chat/send`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W016 — chat — POST /api/v1/chat/upload
- URL: `http://127.0.0.1:9090/api/v1/chat/upload`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W017 — admin — POST /api/v1/tears/admin/assignments/test/999999999/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/assignments/test/999999999/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W018 — admin — POST /api/v1/tears/admin/assignments/999999999/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/assignments/999999999/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W019 — admin — POST /api/v1/tears/admin/requests/999999999/parts
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/parts`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W020 — admin — POST /api/v1/tears/admin/requests/999999999/reports/send
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/reports/send`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W021 — cars — POST /api/v1/tears/cars/extract-owner
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/extract-owner`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W022 — cars — POST /api/v1/tears/cars/register/auto
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/register/auto`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W023 — cars — POST /api/v1/tears/cars/register/manual
- URL: `http://127.0.0.1:9090/api/v1/tears/cars/register/manual`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W024 — customer — POST /api/v1/tears/customer/requests/999999999/final-payment
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/final-payment`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W025 — customer — POST /api/v1/tears/customer/requests/999999999/final-payment/discount-preview
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/final-payment/discount-preview`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W026 — customer — POST /api/v1/tears/customer/requests/999999999/final-payment/999999999/cancel
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/final-payment/999999999/cancel`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W027 — customer — POST /api/v1/tears/customer/requests/999999999/warranty
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/warranty`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W028 — dashboard — POST /api/v1/tears/dashboard/admin/add/employee
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/admin/add/employee`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W029 — dashboard — POST /api/v1/tears/dashboard/admin/assign
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/admin/assign`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W030 — dashboard — POST /api/v1/tears/dashboard/admin/migrate-legacy-rooms
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/admin/migrate-legacy-rooms`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W031 — dashboard — POST /api/v1/tears/dashboard/assign
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/assign`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W032 — employee — POST /api/v1/tears/employee/requests/warranty/999999999/receive
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/warranty/999999999/receive`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W033 — employee — POST /api/v1/tears/employee/requests/999999999/add-parts
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/add-parts`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W034 — employee — POST /api/v1/tears/employee/requests/999999999/assign-pricing-employee
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/assign-pricing-employee`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W035 — employee — POST /api/v1/tears/employee/requests/999999999/purchase/send
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/purchase/send`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W036 — employee — POST /api/v1/tears/employee/requests/999999999/receive
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/receive`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W037 — employee — POST /api/v1/tears/employee/requests/999999999/receive/complete
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/receive/complete`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W038 — employee — POST /api/v1/tears/employee/requests/999999999/receive/images
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/receive/images`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W039 — employee — POST /api/v1/tears/employee/requests/999999999/repair-invoices
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/repair-invoices`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W040 — employee — POST /api/v1/tears/employee/requests/999999999/reports
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/reports`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W041 — employee — POST /api/v1/tears/employee/requests/999999999/reports/send
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/reports/send`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W042 — employee — POST /api/v1/tears/employee/requests/999999999/send-to-pricing
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/send-to-pricing`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W043 — location — POST /api/v1/tears/location/add
- URL: `http://127.0.0.1:9090/api/v1/tears/location/add`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W044 — notifications — POST /api/v1/tears/notifications/device
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/device`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W045 — payment — POST /api/v1/tears/payment/checkout
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/checkout`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W046 — payment — POST /api/v1/tears/payment/mobile/confirm
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/mobile/confirm`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W047 — payment — POST /api/v1/tears/payment/mobile/final/confirm
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/mobile/final/confirm`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W048 — payment — POST /api/v1/tears/payment/mobile/final/prepare/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/mobile/final/prepare/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W049 — payment — POST /api/v1/tears/payment/mobile/prepare
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/mobile/prepare`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W050 — payment — POST /api/v1/tears/payment/requests/999999999/final-payment
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/requests/999999999/final-payment`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W051 — payment — POST /api/v1/tears/payment/wallet/pay-request
- URL: `http://127.0.0.1:9090/api/v1/tears/payment/wallet/pay-request`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W052 — pricing — POST /api/v1/tears/pricing/requests/999999999/purchase/invoices
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/purchase/invoices`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W053 — service-request — POST /api/v1/tears/service-request/cancel/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/cancel/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W054 — service-request — POST /api/v1/tears/service-request/create
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/create`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W055 — service-request — POST /api/v1/tears/service-request/preview
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/preview`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W056 — service-request — POST /api/v1/tears/service-request/review/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/service-request/review/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W057 — ticket — POST /api/v1/tears/ticket/creat
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/creat`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W058 — users — POST /api/v1/tears/users/change-phone/confirm
- URL: `http://127.0.0.1:9090/api/v1/tears/users/change-phone/confirm`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W059 — users — POST /api/v1/tears/users/change-phone/request
- URL: `http://127.0.0.1:9090/api/v1/tears/users/change-phone/request`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W060 — users — POST /api/v1/tears/users/notifications
- URL: `http://127.0.0.1:9090/api/v1/tears/users/notifications`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W061 — wallet — POST /api/v1/tears/wallet/deposit/test
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/deposit/test`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W062 — wallet — POST /api/v1/tears/wallet/final/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/final/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W063 — wallet — POST /api/v1/tears/wallet/initial
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/initial`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W064 — wallet — POST /api/v1/tears/wallet/topup/mobile/confirm
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/topup/mobile/confirm`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W065 — wallet — POST /api/v1/tears/wallet/topup/mobile/prepare
- URL: `http://127.0.0.1:9090/api/v1/tears/wallet/topup/mobile/prepare`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W066 — api/vehicles — POST /api/vehicles/extract-istimara
- URL: `http://127.0.0.1:9090/api/vehicles/extract-istimara`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W067 — chat — PUT /api/v1/chat/999999999/read
- URL: `http://127.0.0.1:9090/api/v1/chat/999999999/read`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W068 — admin — PUT /api/v1/tears/admin/assignments/999999999/pricing-employee
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/assignments/999999999/pricing-employee`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W069 — admin — PUT /api/v1/tears/admin/assignments/999999999/technician
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/assignments/999999999/technician`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W070 — admin — PUT /api/v1/tears/admin/requests/999999999/parts/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/parts/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W071 — admin — PUT /api/v1/tears/admin/requests/999999999/status-override
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/requests/999999999/status-override`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W072 — admin — PUT /api/v1/tears/admin/tickets/999999999/status
- URL: `http://127.0.0.1:9090/api/v1/tears/admin/tickets/999999999/status`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W073 — customer — PUT /api/v1/tears/customer/requests/999999999/delivery
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/delivery`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W074 — customer — PUT /api/v1/tears/customer/requests/999999999/modify
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/modify`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W075 — customer — PUT /api/v1/tears/customer/requests/999999999/reject
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/reject`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W076 — customer — PUT /api/v1/tears/customer/requests/999999999/reports/999999999/parts/decisions
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/reports/999999999/parts/decisions`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W077 — customer — PUT /api/v1/tears/customer/requests/999999999/reports/999999999/parts/999999999/decision
- URL: `http://127.0.0.1:9090/api/v1/tears/customer/requests/999999999/reports/999999999/parts/999999999/decision`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W078 — dashboard — PUT /api/v1/tears/dashboard/admin/employees/999999999/deactivate
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/admin/employees/999999999/deactivate`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W079 — dashboard — PUT /api/v1/tears/dashboard/admin/reset-password
- URL: `http://127.0.0.1:9090/api/v1/tears/dashboard/admin/reset-password`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W080 — employee — PUT /api/v1/tears/employee/requests/999999999/parts/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/parts/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W081 — employee — PUT /api/v1/tears/employee/requests/999999999/pricing-employee
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/pricing-employee`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W082 — employee — PUT /api/v1/tears/employee/requests/999999999/status
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/status`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W083 — employee — PUT /api/v1/tears/employee/requests/999999999/send-to-customer
- URL: `http://127.0.0.1:9090/api/v1/tears/employee/requests/999999999/send-to-customer`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W084 — notifications — PUT /api/v1/tears/notifications/notification/999999999/read
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/notification/999999999/read`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W085 — notifications — PUT /api/v1/tears/notifications/read-all
- URL: `http://127.0.0.1:9090/api/v1/tears/notifications/read-all`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W086 — pricing — PUT /api/v1/tears/pricing/requests/999999999/finish-pricing
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/finish-pricing`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W087 — pricing — PUT /api/v1/tears/pricing/requests/999999999/prising
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/prising`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W088 — pricing — PUT /api/v1/tears/pricing/requests/999999999/purchase/complete
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/purchase/complete`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W089 — pricing — PUT /api/v1/tears/pricing/requests/999999999/start
- URL: `http://127.0.0.1:9090/api/v1/tears/pricing/requests/999999999/start`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W090 — ticket — PUT /api/v1/tears/ticket/update/999999999/status
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/update/999999999/status`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W091 — ticket — PUT /api/v1/tears/ticket/warranty/999999999/approve
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/warranty/999999999/approve`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W092 — ticket — PUT /api/v1/tears/ticket/warranty/999999999/reject
- URL: `http://127.0.0.1:9090/api/v1/tears/ticket/warranty/999999999/reject`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

### W093 — users — PUT /api/v1/tears/users/dev/make-admin/999999999
- URL: `http://127.0.0.1:9090/api/v1/tears/users/dev/make-admin/999999999`
- Body: `{}`
- Status: **403** (المتوقع: 401|403) → **PASS**
- ملاحظة: بدون توكن ومعرّف غير موجود: يجب الرفض قبل الوصول للكود
- Response: ``

