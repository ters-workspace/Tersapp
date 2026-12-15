# المصادقة والتوكنات والصلاحيات

> المصادر:
> - `Controller/AuthController.java`، `Service/AuthService.java`، `Model/JwtUtil.java`
> - `Config/JwtAuthenticationFilter.java`، `Config/ConfigurationSecurity.java`
> - `Config/JwtChannelInterceptor.java`، `Config/WebSocketSubscriptionGuard.java`
> - `@PreAuthorize` في الـ Controllers، وفحوص الأدوار داخل الخدمات

## 1. الوضع الحالي للـ OTP (مهم جدًا)

**OTP ثابت `123456` لكل العمليات:**
- تسجيل العميل ودخوله؛
- دخول الموظف؛
- استعادة كلمة المرور؛
- تغيير الجوال.

كود الإرسال الحقيقي عبر Twilio معلّق داخل `AuthService`، والخادم يطبع `OTP = 123456` في السجل فقط. لا يُرسل أي SMS.

- **للـ Frontend:** صمّم الشاشات كأن OTP حقيقي، بستة أرقام وزر لإعادة الإرسال. لا تفترض أن القيمة ثابتة.
- **للـ Backend:** يجب تفعيل الإرسال الحقيقي قبل الإنتاج، وإلا يستطيع أي شخص الدخول بأي رقم جوال مسجّل.

## 2. العميل: التسجيل والدخول

```mermaid
sequenceDiagram
    participant App
    participant API
    App->>API: POST /api/v1/tears/auth/customer/register {fullName, phoneNumber, dateOfBirth}
    API-->>App: 200 ApiResponse {success:true, message:"OTP sent to ..."}
    App->>API: POST /api/v1/tears/auth/customer/verify {phoneNumber, otp}
    API-->>App: 200 ApiResponse {data: TokenResponseDto}
    Note over App: دخول لاحق
    App->>API: POST /api/v1/tears/auth/customer/login/send-otp {phoneNumber}
    App->>API: POST /api/v1/tears/auth/customer/verify {phoneNumber, otp}
```

| الخطوة | Endpoint | الجسم | الرد الناجح | أخطاء متوقعة (400 ما لم يُذكر) |
|---|---|---|---|---|
| تسجيل | `POST /api/v1/tears/auth/customer/register` | `CustomerRegisterDTO`، يُتحقق منه بـ `@Valid`: `fullName` إلزامي، و`phoneNumber` بلا قيد صيغة، و`dateOfBirth` (`LocalDate`) يجب أن يكون في الماضي (`@Past`) | `ApiResponse{success:true, message}` | `رقم الجوال مستخدم مسبقا` |
| إعادة الإرسال | `POST /api/v1/tears/auth/customer/resend-otp` | `{"phoneNumber":"+9665XXXXXXXX"}` | `ApiResponse` | `User not found`، `Not a customer` |
| بدء الدخول | `POST /api/v1/tears/auth/customer/login/send-otp` | `{"phoneNumber":"..."}` | `ApiResponse` | `Phone number not registered...`، `Account not active...` |
| التحقق (تسجيل أو دخول) | `POST /api/v1/tears/auth/customer/verify` | `{"phoneNumber":"...","otp":"123456"}` | `ApiResponse{success:true, message:"User verified successfully", data: TokenResponseDto}` | `User not found`، `Invalid OTP` |

**صيغة الجوال:** لا يوجد تحقق من الصيغة في الكود. البحث مطابق حرفيًا للنص المحفوظ، فاحفظ صيغة واحدة ثابتة في التطبيق، مثل `+9665XXXXXXXX`.

**ملاحظات على التسجيل:**
- التسجيل ينشئ المستخدم بحالة `ACTIVE` مباشرة، وينشئ محفظة رصيدها 0.
- التسجيل لا يعيد توكنًا. التوكن يأتي من خطوة `verify`.

### `TokenResponseDto`

```json
{
  "accessToken": "eyJ...",
  "refreshToken": "eyJ...",
  "accessTokenExpiresIn": 21600,
  "refreshTokenExpiresIn": 2592000,
  "tokenType": "Bearer"
}
```

**غير مؤكد:** وحدة الحقلين `accessTokenExpiresIn` و`refreshTokenExpiresIn`.
- القيم في الإعداد بالملّي ثانية: 21,600,000 للـ Access (6 ساعات)، و2,592,000,000 للـ Refresh (30 يومًا).
- `JwtUtil` يعرض دالتي `getAccessExpirationSeconds` و`getRefreshExpirationSeconds`، فالمتوقع أن تكون القيم بالثواني (21600 و2592000).
- للتأكد: اقرأ الحقلين في رد فعلي.

## 3. الموظف والأدمن: الدخول (خطوتان)

| الخطوة | Endpoint | الجسم | الرد |
|---|---|---|---|
| 1 | `POST /api/v1/tears/auth/employee/login` | `{"email":"...","password":"..."}` | `ApiResponse{success:true, message:"OTP sent successfully"}`. الخطوة تفحص البريد وكلمة المرور والدور (`EMPLOYEE` أو `ADMIN`) وأن الحساب غير معطّل |
| 2 | `POST /api/v1/tears/auth/employee/verify` | `{"email":"...","otp":"..."}` | `TokenResponseDto` **مباشرة**، بدون غلاف `ApiResponse` |

⛔ **ثغرة حرجة في الخطوة 2:**
- لا تتحقق من نجاح الخطوة 1، فتكفي معرفة البريد للحصول على توكن، دون كلمة المرور.
- تعيد الحساب المعطّل (`INACTIVE`) إلى `ACTIVE`.

موثقة في [KNOWN_ISSUES](KNOWN_ISSUES_AND_TEST_STATUS.md). يجب أن يستدعي الـ Frontend الخطوتين بالترتيب دائمًا.

**`mustChangePassword`:** الموظف الذي تنشئه الإدارة يحمل `mustChangePassword=true` (`Employee.mustChangePassword`)، لكن **هذا الحقل لا يظهر في أي رد حاليًا**:
- `OutDTO/LoginResponse` يحتويه، لكنه غير مستخدم في أي مكان.
- لذلك لا يستطيع الـ Frontend معرفة وجوب تغيير كلمة المرور.

يحتاج هذا تعديلًا في الـ Backend، مثل إضافة الحقل إلى رد `employee/verify` أو إلى ملف الموظف. حتى يُضاف، اعرض خيار «تغيير كلمة المرور» يدويًا.

### استعادة كلمة المرور (موظف/أدمن فقط)

| الخطوة | Endpoint | الجسم | الرد |
|---|---|---|---|
| 1 | `POST /api/v1/tears/auth/password/reset/send-otp` | `{"phoneNumber":"..."}` | `ApiResponse` |
| 2 | `POST /api/v1/tears/auth/password/reset/verify-otp` | `{"phoneNumber":"...","otp":"..."}` | `ApiResponse{data:{resetToken}}`. **الرمز صالح دقيقة واحدة فقط** |
| 3 | `POST /api/v1/tears/auth/password/reset` | `{"resetToken":"...","newPassword":"...","confirmPassword":"..."}` | `ApiResponse` |

**ملاحظات على الاستعادة:**
- صلاحية الرمز دقيقة واحدة قصيرة جدًا. اجعل الخطوتين 2 و3 متتاليتين في شاشة واحدة.
- لا يوجد حد أدنى لقوة كلمة المرور في الكود.

### تغيير كلمة المرور بعد الدخول

`PUT /api/v1/tears/auth/change-password` بالجسم `{"newPassword","confirmPassword"}` وتوكن صالح.

- **لا يطلب كلمة المرور الحالية** (Medium).
- يلغي `mustChangePassword` للموظف.

### إعادة تعيين كلمة مرور الأدمن

`PUT /api/v1/tears/dashboard/admin/reset-password` (ADMIN فقط) بالجسم `{email, newPassword, confirmPassword}`.

- يغيّر كلمة مرور أي حساب ADMIN بالبريد، دون كلمة المرور القديمة.
- يفعّل الحساب.

## 4. التوكنات والجلسة

| البند | القيمة | المصدر |
|---|---|---|
| نوع التوكن | JWT؛ `subject` = رقم الجوال؛ ادعاءات (claims): `role` و`type` (`ACCESS`/`REFRESH`) | `JwtUtil` |
| مدة Access | 6 ساعات (`jwt.access-expiration=21600000` ms) | `application.properties` |
| مدة Refresh | 30 يومًا (`jwt.refresh-expiration=2592000000` ms) | `application.properties` |
| الإرسال | `Authorization: Bearer <accessToken>` | `JwtAuthenticationFilter` |
| تخزين Refresh | يُحفظ في جدول `refresh_token`، ويُبطل عند الاستخدام أو الخروج | `AuthService.generateTokens/refreshToken/logout` |

### أخطاء التوكن (401 بالجسم الموحد مع الحقل `error`)

| `error` | المعنى | ماذا يفعل التطبيق |
|---|---|---|
| `ACCESS_TOKEN_EXPIRED` | انتهت صلاحية Access | استدعِ `/auth/refresh` مرة واحدة ثم أعد الطلب |
| `ACCESS_TOKEN_INVALID` | توكن تالف، أو Refresh أُرسل مكان Access | تسجيل خروج |
| `USER_NOT_FOUND` | المستخدم حُذف أو تغيّر جواله | تسجيل خروج |
| `UNAUTHENTICATED` | لا يوجد توكن على مسار محمي | شاشة الدخول |
| `ACCESS_DENIED` (403) | الدور غير مسموح | رسالة «غير مصرح» |

### التجديد (`POST /api/v1/tears/auth/refresh`)

- **الجسم:** `{"refreshToken":"..."}`
- **الرد:** `TokenResponseDto` جديد.
- **التدوير:** الـ Refresh القديم يُبطل فورًا، فاحفظ الجديد قبل أي طلب آخر.
- **الأخطاء:** `401` مع `REFRESH_TOKEN_INVALID` (تالف، أو مستخدم سابقًا، أو منتهٍ). عندها سجّل خروج المستخدم.
- **التزامن:** اجعل التجديد عملية واحدة مشتركة بين الطلبات المتزامنة. إذا استُخدم Refresh مرتين، يفشل الطلب الثاني.

### الخروج (`POST /api/v1/tears/auth/logout`)

- **الجسم:** `{"refreshToken":"..."}`
- **الرد:** `204`.
- يبطل الـ Refresh فقط. **الـ Access يبقى صالحًا حتى انتهائه (حتى 6 ساعات)**، فاحذفه من الجهاز.
- ألغِ تسجيل جهاز FCM قبل الخروج: `DELETE /api/v1/tears/notifications/notifications/device`.

### معلومة مهمة عن الأدوار

يُقرأ الدور من **التوكن** وليس من قاعدة البيانات. إذا تغيّر دور المستخدم أو عُطّل حسابه، يبقى التوكن الحالي بدوره القديم حتى ينتهي.

### `GET /api/v1/tears/auth/me`

- مسار عام.
- مع توكن صالح يعيد `ApiResponse{success:true, data: AuthStatusDto}`.
- بدون توكن، أو بتوكن غير صالح، يعيد `ApiResponse{success:false, data:{authenticated:false, role:"GUEST"}}`.

`AuthStatusDto`:

```json
{ "authenticated": true, "userId": 12, "empId": null, "custmId": 7, "name": "اسم تجريبي", "role": "CUSTOMER" }
```

## 5. الأدوار والصلاحيات الفعلية

### كيف تُفرض الصلاحية

1. **قاعدة المسار** في `ConfigurationSecurity`، وأول تطابق هو المعتمد:

   | المسار | الوصول |
   |---|---|
   | `/auth/**`، `/content/**`، بيانات السيارات العامة، callbacks الدفع، `/uploads/**` | عام |
   | `/coupons/admin/**`، `/admin/**`، `/dashboard/admin/**`، `/admin/payment-settings/**`، `/wallet/deposit/test` | ADMIN |
   | `/coupons/customer/**`، `/payment/**`، `/wallet/**`، `/customer/**`، `/service-request/**`، `/location/**`، `/cars/my-car|register|update|delete|details|extract-owner` | CUSTOMER |
   | `/employee/**`، `/pricing/**` | EMPLOYEE |
   | كل ما عدا ذلك | أي مستخدم مسجّل |

2. **`@PreAuthorize`** على الدوال:
   - `CouponController`: ADMIN/CUSTOMER لكل عملية.
   - `CustomerRequestController`: CUSTOMER.
   - `EmployeeRequestController`: EMPLOYEE.
   - `AdminController` و`AdminAssignmentController` و`AdminRequestReportController` و`AdminTicketController`: ADMIN.

3. **فحوص داخل الخدمات** حسب نوع الموظف والإسناد:
   - تغيير حالة الطلب: للفني المسند فقط (`RequestWorkflowService.updateStatus`).
   - التسعير والشراء: لموظف `PRICING` المسند.
   - التذاكر ومراجعة الضمان: لموظف `SUPPORT` أو الأدمن.
   - إنشاء التذكرة: للفني (`TECHNICIAN`) فقط.
   - الفواتير: لرافعها أو الأدمن (`InvoiceAccessPolicy`).
   - الدردشة: لأطراف الغرفة أو الأدمن (`ChatAccessPolicy`).
   - بيانات العميل: لصاحبها، مثل الطلب والضمان والمحاولة.

> **الأدمن ليس موظفًا:** مسارات `/api/v1/tears/employee/**` و`/api/v1/tears/pricing/**` تتطلب `ROLE_EMPLOYEE`، فيحصل `ADMIN` عليها على `403`. للأدمن مسارات موازية تحت `/api/v1/tears/admin/requests/**` و`/api/v1/tears/dashboard/**`.

### مصفوفة الصلاحيات

`Customer` = العميل صاحب البيانات فقط. `Technician` و`Pricing` و`Support` أنواع `EMPLOYEE` (`EmployeeRole`). ✅ = مسموح، ❌ = ممنوع، ⚠️ = مسموح بسبب ثغرة.

| العملية | Guest | Customer | Technician | Pricing | Support | Admin |
|---|---|---|---|---|---|---|
| التسجيل والدخول وOTP والتجديد | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| المحتوى (الشروط/الخصوصية/الأسئلة) | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| ماركات وموديلات السيارات، والمواعيد المتاحة ليوم | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| إدارة سياراتي ومواقعي | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| إنشاء طلب = الدفع الأول | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| مشاهدة طلباتي وتفاصيلها وخطها الزمني | ❌ | ✅ (طلباته) | — | — | — | — |
| مشاهدة الطلبات (قائمة الموظف) | ❌ | ❌ | ✅ (المسندة له + بحث عام) | ✅ (طلبات التسعير) | جزئي (عبر التذاكر) | ✅ (الكل) |
| تعديل طلب قبل الدفع | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| إلغاء الطلب (قبل استلام السيارة) | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| إسناد الطلبات وتغيير المسؤول | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ |
| استلام السيارة وتغيير الحالة | ❌ | ❌ | ✅ (المسند فقط) | ❌ | ❌ | ✅ (تجاوز `status-override`) |
| تسجيل القطع وتعديلها | ❌ | ❌ | ✅ | ❌ | ❌ | ✅ (`/admin/requests/{id}/parts`) |
| اختيار موظف التسعير | ❌ | ❌ | ✅ | ❌ | ❌ | ✅ |
| التسعير | ❌ | ❌ | ❌ | ✅ (المسند) | ❌ | ❌ |
| إنشاء تقرير الإصلاح وإرساله | ❌ | ❌ | ✅ | ❌ | ❌ | ✅ (`reports/send`) |
| الموافقة على القطع أو رفضها | ❌ | ✅ (طلبه) | ❌ | ❌ | ❌ | ❌ |
| دفع القطع | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| الشراء وفاتورة الشراء | ❌ | ❌ | إرسال للشراء | ✅ | ❌ | قراءة |
| فاتورة الإصلاح | ❌ | ❌ | ✅ | ❌ | ❌ | قراءة |
| عرض الفواتير | ❌ | ❌ | ما رفعه | ما رفعه | ❌ | ✅ |
| الاسترداد | ❌ | تلقائي عند الإلغاء (للمحفظة) | ❌ | ❌ | ❌ | ❌ (لا يوجد Endpoint استرداد يدوي) |
| إدارة الكوبونات | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ |
| التحقق من كوبون وعرض كوبوناتي ورصيدها | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| المحفظة (رصيد، شحن، دفع) | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ |
| إيداع تجريبي `wallet/deposit/test` | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ (في محفظته هو) |
| إنشاء تذكرة دعم | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ |
| معالجة التذاكر | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ |
| طلب ضمان | ❌ | ✅ (خلال 30 يومًا من التسليم) | ❌ | ❌ | ❌ | ❌ |
| قبول الضمان أو رفضه | ❌ | ❌ | ❌ | ❌ | ✅ | ✅ |
| تنفيذ الضمان (استلام/حالات) | ❌ | ❌ | ✅ | ❌ | ❌ | ❌ |
| الدردشة | ❌ | أطراف الغرفة | أطراف الغرفة | أطراف الغرفة | أطراف الغرفة | ✅ كل الغرف |
| إدارة الموظفين (إنشاء/تعطيل) | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ |
| بيانات العملاء (اسم وجوال) | ❌ | نفسه | داخل الطلب المسند | داخل الطلب | داخل التذكرة | ✅ (`coupons/admin/customers`، `dashboard/contact`) |
| إعدادات بوابات الدفع | ❌ | ❌ | ❌ | ❌ | ❌ | ✅ |
| **حذف مستخدم بالجوال** `auth/dev/delete/{phone}` | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ✅ |
| **توكن أدمن** `auth/dev/admin-token` | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ✅ |
| **ترقية إلى أدمن** `users/dev/make-admin/{id}` | ❌ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ✅ |
| **حذف مستخدم بالمعرّف** `users/delete/{id}` | غير مؤكد* | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ⚠️ ✅ | ✅ |

\* `ConfigurationSecurity` يضع النمط `"api/v1/tears/users/delete/**"` في `permitAll`، **بدون `/` في أوله**:
- إن طابقه Spring، يصبح المسار عامًا تمامًا.
- وإن لم يطابقه، يكفي أي توكن.

في الحالتين لا يوجد فحص للأدمن. **للتحقق:** طلب `DELETE` بلا توكن على بيئة اختبار ببيانات وهمية.

## 6. المسارات الحساسة: الحالة في النسخة الحالية

| المسار | الحالة الآن | هل يُعرض للـ Frontend؟ |
|---|---|---|
| `POST /api/v1/tears/auth/dev/admin-token` | **عام** ويعيد توكن أدمن حقيقيًا لحساب مضمّن في الكود | ⛔ لا. يجب حذفه أو تقييده ببيئة التطوير |
| `DELETE /api/v1/tears/auth/dev/delete/{phone}` | **عام** ويحذف أي مستخدم | ⛔ لا |
| `PUT /api/v1/tears/users/dev/make-admin/{userId}` | أي مستخدم مسجّل، ولو عميل | ⛔ لا |
| `DELETE /api/v1/tears/users/delete/{userId}` | أي مستخدم مسجّل على الأقل، بلا فحص ملكية | ⛔ لا. يحتاج Endpoint «حذف حسابي» آمن |
| `POST /api/v1/tears/auth/employee/verify` | يتجاوز كلمة المرور | ⚠️ يُستخدم بعد `employee/login` فقط حتى يُصلح |
| كوبونات الإدارة `/coupons/new|update|disable|enable|delete|all|admin/**` | **أُصلحت:** ADMIN فقط، ومختبرة في `CouponControllerSecurityTest` | ✅ للوحة الإدارة |
| `GET /coupons/admin/customers` (أسماء وجوالات العملاء) | **أُصلح:** ADMIN فقط | ✅ للوحة الإدارة |
| `POST /wallet/deposit/test` | **أُصلح جزئيًا:** ADMIN فقط، ويودع في محفظة الأدمن نفسه دون دفع | 🔧 لا يُستخدم في التطبيق |
| `GET /api/vehicles/test-openai` | أي مستخدم مسجّل، ويستدعي OpenAI بتكلفة | ⛔ لا |
| `GET /admin/payment-settings/{provider}` | ADMIN، ويعيد `secretKey` كما هو | ⚠️ لا يُعرض السر في الواجهة |
| `POST /admin/assignments/test/...` | ADMIN، ومطابق للإسناد العادي | 🔧 لا |
| `GET /notifications/admin/devices` | فحص الأدمن داخل الدالة، ويعيد 400 بدل 403 لغير الأدمن | ✅ للإدارة |

## 7. صلاحيات WebSocket

- **الاتصال:** `CONNECT` يتطلب الترويسة `Authorization: Bearer <accessToken>` من نوع ACCESS. بدونها يُرفض الاتصال.
- **الاشتراك:** يمر على `WebSocketSubscriptionGuard`. الاشتراك غير المسموح **يُتجاهل بصمت**، فلا تصل أي رسائل ولا يصل خطأ. التفاصيل في [NOTIFICATIONS_AND_WEBSOCKET.md](NOTIFICATIONS_AND_WEBSOCKET.md#الاشتراكات-والصلاحيات).
