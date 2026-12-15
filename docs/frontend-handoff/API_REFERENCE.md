# مرجع الـ API الكامل – Tears Backend

> مولَّد من الكود الفعلي (Controllers + `ConfigurationSecurity` + `@PreAuthorize` + DTOs) بتاريخ 2026-12-13. عدد العمليات: **254** (منها 3 عمليات STOMP وصفحة `/`).

## كيف تقرأ هذا المرجع

- **الوصول الفعلي** = قاعدة المسار في `ConfigurationSecurity` (أول تطابق) مع `@PreAuthorize` على الدالة. القيم: عام، أي مستخدم مسجّل، `CUSTOMER`، `EMPLOYEE`، `ADMIN`. الدور يأتي من التوكن (`ROLE_` + role). الأدمن **ليس** موظفًا: مسارات `/employee/**` و `/pricing/**` لا يصلها `ADMIN`.
- **JWT**: ترويسة `Authorization: Bearer <accessToken>`. بدون توكن على مسار محمي = `401` بالجسم `{success:false, error:"UNAUTHENTICATED", message, messageKey, messageAr, messageEn}`، وبدور غير مسموح = `403` (`ACCESS_DENIED`).
- **اللغة**: `Accept-Language: en` أو `?lang=en` تجعل `message` بالإنجليزية؛ الافتراضي العربية. كل رد من نوع `ApiResponse` يحمل `messageKey` و `messageAr` و `messageEn`.
- **أخطاء الأعمال** (`ApiException`) تعود افتراضيًا بـ `400` وجسم `ApiResponse` بـ `success:false`، إلا إن حدد الكود رمزًا آخر (401/403/404/409). انظر [KNOWN_ISSUES_AND_TEST_STATUS.md](KNOWN_ISSUES_AND_TEST_STATUS.md#أكواد-الأخطاء).
- **`ApiResponse`**: `{success, message, messageKey, messageAr, messageEn, data, token}` (الحقول الفارغة لا تُرسل). نوع `data` لا يظهر في توقيع الدالة؛ ذُكر في الوصف حين يكون معروفًا من الكود.
- **المبالغ**: الحقول المنتهية بـ `Halalah` أو `amount` في المحفظة/Moyasar بالهللة (1 ريال = 100 هللة)، وبقية المبالغ `Double` بالريال.
- **التواريخ**: `LocalDate` = `"2026-12-31"`، `LocalTime` = `"10:00:00"`، `LocalDateTime` = `"2026-12-31T10:00:00"` (بدون منطقة زمنية؛ توقيت الخادم/الرياض).
- **Enums** تُرسل وتُستقبل **نصًا** بالاسم الإنجليزي (مثل `"APPLE_PAY"`)، وليس رقمًا ولا النص العربي.
- **الحالة**: ✅ جاهز للربط · ⚠️ يحتاج اختبارًا أو تكاملًا · ⛔ غير آمن – لا يُستخدم · 🔧 داخلي · ↩️ قديم له بديل.
- **اختبار**: «MockMvc» = مختبر أمنيًا على مستوى Controller في الاختبارات الآلية. غير ذلك: منطق الخدمة مختبر في اختبارات الوحدة حيث يُذكر في [KNOWN_ISSUES_AND_TEST_STATUS.md](KNOWN_ISSUES_AND_TEST_STATUS.md)، و **لم يُختبر أي Endpoint على خادم حقيقي بتوكن في هذه المراجعة**.

## الفهرس

- [المصادقة Authentication](#المصادقة-authentication) – 15
- [المستخدمون والملف الشخصي Users](#المستخدمون-والملف-الشخصي-users) – 9
- [السيارات Cars](#السيارات-cars) – 11
- [المواقع Locations](#المواقع-locations) – 3
- [طلبات الصيانة للعميل Service Requests](#طلبات-الصيانة-للعميل-service-requests) – 15
- [تقارير وموافقات ودفعات وضمان العميل Customer Requests](#تقارير-وموافقات-ودفعات-وضمان-العميل-customer-requests) – 23
- [الدفع و Moyasar Payments](#الدفع-و-moyasar-payments) – 13
- [المحفظة Wallet](#المحفظة-wallet) – 7
- [الكوبونات Coupons](#الكوبونات-coupons) – 24
- [الإشعارات Notifications](#الإشعارات-notifications) – 8
- [الدردشة REST Chat](#الدردشة-rest-chat) – 8
- [الدردشة STOMP Chat WebSocket](#الدردشة-stomp-chat-websocket) – 3
- [طلبات الموظف (الفني) Employee Requests](#طلبات-الموظف-الفني-employee-requests) – 39
- [التسعير والشراء Pricing](#التسعير-والشراء-pricing) – 10
- [التذاكر والدعم ومراجعة الضمان Tickets / Support](#التذاكر-والدعم-ومراجعة-الضمان-tickets--support) – 13
- [فواتير الشراء والإصلاح Invoices](#فواتير-الشراء-والإصلاح-invoices) – 3
- [لوحة الإدارة Admin Dashboard](#لوحة-الإدارة-admin-dashboard) – 18
- [إسناد الطلبات Admin Assignments](#إسناد-الطلبات-admin-assignments) – 4
- [إدارة الطلبات والتقارير Admin Requests](#إدارة-الطلبات-والتقارير-admin-requests) – 12
- [تذاكر الإدارة Admin Tickets](#تذاكر-الإدارة-admin-tickets) – 3
- [إعدادات بوابات الدفع Payment Settings](#إعدادات-بوابات-الدفع-payment-settings) – 2
- [المحتوى Content](#المحتوى-content) – 8
- [الاستمارة Istimara](#الاستمارة-istimara) – 2
- [أخرى Misc](#أخرى-misc) – 1

## المصادقة Authentication

المصدر: `src/main/java/org/example/tears/Controller/AuthController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/auth/customer/register` | تسجيل عميل جديد وإرسال OTP (حاليًا OTP ثابت للتطوير) | عام (بدون توكن) | ⚠️ |
| 2 | POST | `/api/v1/tears/auth/customer/verify` | التحقق من OTP للعميل (تسجيل أو دخول) ويعيد التوكنات في data | عام (بدون توكن) | ⚠️ |
| 3 | POST | `/api/v1/tears/auth/customer/resend-otp` | إعادة إرسال OTP للعميل | عام (بدون توكن) | ⚠️ |
| 4 | POST | `/api/v1/tears/auth/dev/admin-token` | يصدر توكن أدمن لحساب مضمّن في الكود – بلا أي تسجيل دخول | عام (بدون توكن) | ⛔ |
| 5 | POST | `/api/v1/tears/auth/customer/login/send-otp` | بدء دخول العميل برقم الجوال (OTP) | عام (بدون توكن) | ⚠️ |
| 6 | POST | `/api/v1/tears/auth/employee/login` | الخطوة 1 لدخول الموظف/الأدمن: بريد + كلمة مرور | عام (بدون توكن) | ⚠️ |
| 7 | POST | `/api/v1/tears/auth/password/reset/send-otp` | إرسال OTP لاستعادة كلمة مرور موظف/أدمن | عام (بدون توكن) | ⚠️ |
| 8 | POST | `/api/v1/tears/auth/password/reset/verify-otp` | التحقق من OTP الاستعادة؛ يعيد resetToken صالح دقيقة واحدة | عام (بدون توكن) | ⚠️ |
| 9 | POST | `/api/v1/tears/auth/password/reset` | تعيين كلمة المرور بالـ resetToken | عام (بدون توكن) | ⚠️ |
| 10 | PUT | `/api/v1/tears/auth/change-password` | تغيير كلمة المرور للمستخدم الحالي (لا يطلب القديمة) | عام (بدون توكن) | ⚠️ |
| 11 | POST | `/api/v1/tears/auth/employee/verify` | الخطوة 2 لدخول الموظف: بريد + OTP ويعيد التوكنات | عام (بدون توكن) | ⛔ |
| 12 | GET | `/api/v1/tears/auth/me` | حالة المستخدم الحالي؛ بدون توكن صالح يعيد role=GUEST | عام (بدون توكن) | ✅ |
| 13 | DELETE | `/api/v1/tears/auth/dev/delete/{phone}` | حذف مستخدم برقم جواله – بلا تسجيل دخول | عام (بدون توكن) | ⛔ |
| 14 | POST | `/api/v1/tears/auth/refresh` | تجديد التوكنات (تدوير: القديم يُبطل) | عام (بدون توكن) | ✅ |
| 15 | POST | `/api/v1/tears/auth/logout` | إبطال refresh token (يعيد 204) | عام (بدون توكن) | ✅ |

### POST /api/v1/tears/auth/customer/register

| البند | القيمة |
|---|---|
| الوظيفة | تسجيل عميل جديد وإرسال OTP (حاليًا OTP ثابت للتطوير) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CustomerRegisterDTO`](DTO_AND_ENUM_REFERENCE.md#customerregisterdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `fullName`: String **مطلوب**<br>`phoneNumber`: String<br>`dateOfBirth`: LocalDate @Past<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: user + customer + wallet |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | تسجيل عميل جديد + إرسال OTP |
| المصدر | `AuthController.java:28` |

### POST /api/v1/tears/auth/customer/verify

| البند | القيمة |
|---|---|
| الوظيفة | التحقق من OTP للعميل (تسجيل أو دخول) ويعيد التوكنات في data |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`VerifyOtpDTO`](DTO_AND_ENUM_REFERENCE.md#verifyotpdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `phoneNumber`: String **مطلوب**<br>`otp`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: refresh token |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | تفعيل حساب العميل بالـ OTP |
| المصدر | `AuthController.java:34` |

### POST /api/v1/tears/auth/customer/resend-otp

| البند | القيمة |
|---|---|
| الوظيفة | إعادة إرسال OTP للعميل |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`PhoneNumberDTO`](DTO_AND_ENUM_REFERENCE.md#phonenumberdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `phoneNumber`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء (طباعة في السجل) |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | إعادة إرسال OTP للعميل |
| المصدر | `AuthController.java:43` |

### POST /api/v1/tears/auth/dev/admin-token

| البند | القيمة |
|---|---|
| الوظيفة | يصدر توكن أدمن لحساب مضمّن في الكود – بلا أي تسجيل دخول |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: refresh token |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `AuthController.java:48` |

### POST /api/v1/tears/auth/customer/login/send-otp

| البند | القيمة |
|---|---|
| الوظيفة | بدء دخول العميل برقم الجوال (OTP) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`PhoneNumberDTO`](DTO_AND_ENUM_REFERENCE.md#phonenumberdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `phoneNumber`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | تسجيل دخول عميل |
| المصدر | `AuthController.java:59` |

### POST /api/v1/tears/auth/employee/login

| البند | القيمة |
|---|---|
| الوظيفة | الخطوة 1 لدخول الموظف/الأدمن: بريد + كلمة مرور |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`LoginDTO`](DTO_AND_ENUM_REFERENCE.md#logindto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `email`: String<br>`password`: String<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | تسجيل دخول موظف |
| المصدر | `AuthController.java:65` |

### POST /api/v1/tears/auth/password/reset/send-otp

| البند | القيمة |
|---|---|
| الوظيفة | إرسال OTP لاستعادة كلمة مرور موظف/أدمن |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`SendOtpDto`](DTO_AND_ENUM_REFERENCE.md#sendotpdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `phoneNumber`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AuthController.java:73` |

### POST /api/v1/tears/auth/password/reset/verify-otp

| البند | القيمة |
|---|---|
| الوظيفة | التحقق من OTP الاستعادة؛ يعيد resetToken صالح دقيقة واحدة |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`VerifyOtpDTO`](DTO_AND_ENUM_REFERENCE.md#verifyotpdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `phoneNumber`: String **مطلوب**<br>`otp`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AuthController.java:87` |

### POST /api/v1/tears/auth/password/reset

| البند | القيمة |
|---|---|
| الوظيفة | تعيين كلمة المرور بالـ resetToken |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ResetPasswordDto`](DTO_AND_ENUM_REFERENCE.md#resetpassworddto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `resetToken`: String **مطلوب**<br>`newPassword`: String<br>`confirmPassword`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AuthController.java:102` |

### PUT /api/v1/tears/auth/change-password

| البند | القيمة |
|---|---|
| الوظيفة | تغيير كلمة المرور للمستخدم الحالي (لا يطلب القديمة) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ChangePasswordDTO`](DTO_AND_ENUM_REFERENCE.md#changepassworddto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `newPassword`: String<br>`confirmPassword`: String<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | تغيير كلمة المرور بعد تسجيل الدخول |
| المصدر | `AuthController.java:121` |

### POST /api/v1/tears/auth/employee/verify

| البند | القيمة |
|---|---|
| الوظيفة | الخطوة 2 لدخول الموظف: بريد + OTP ويعيد التوكنات |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`VerifyEmployeeOtpDTO`](DTO_AND_ENUM_REFERENCE.md#verifyemployeeotpdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `email`: String<br>`otp`: String<br> |
| Response 200 | [`TokenResponseDto`](DTO_AND_ENUM_REFERENCE.md#tokenresponsedto) |
| حقول الرد | `accessToken`: String<br>`refreshToken`: String<br>`accessTokenExpiresIn`: long<br>`refreshTokenExpiresIn`: long<br>`tokenType`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: refresh token؛ يفعّل الحساب |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `AuthController.java:136` |

### GET /api/v1/tears/auth/me

| البند | القيمة |
|---|---|
| الوظيفة | حالة المستخدم الحالي؛ بدون توكن صالح يعيد role=GUEST |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AuthController.java:150` |

### DELETE /api/v1/tears/auth/dev/delete/{phone}

| البند | القيمة |
|---|---|
| الوظيفة | حذف مستخدم برقم جواله – بلا تسجيل دخول |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | phone:String |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: حذف |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `AuthController.java:155` |

### POST /api/v1/tears/auth/refresh

| البند | القيمة |
|---|---|
| الوظيفة | تجديد التوكنات (تدوير: القديم يُبطل) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`RefreshTokenRequestDto`](DTO_AND_ENUM_REFERENCE.md#refreshtokenrequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `refreshToken`: String<br> |
| Response 200 | [`TokenResponseDto`](DTO_AND_ENUM_REFERENCE.md#tokenresponsedto) |
| حقول الرد | `accessToken`: String<br>`refreshToken`: String<br>`accessTokenExpiresIn`: long<br>`refreshTokenExpiresIn`: long<br>`tokenType`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AuthController.java:161` |

### POST /api/v1/tears/auth/logout

| البند | القيمة |
|---|---|
| الوظيفة | إبطال refresh token (يعيد 204) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`RefreshTokenRequestDto`](DTO_AND_ENUM_REFERENCE.md#refreshtokenrequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `refreshToken`: String<br> |
| Response 200 | `Void` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AuthController.java:174` |

## المستخدمون والملف الشخصي Users

المصدر: `src/main/java/org/example/tears/Controller/UserController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/users/customer/profile` | ملف العميل | أي مستخدم مسجّل | ✅ |
| 2 | GET | `/api/v1/tears/users/employee/profile` | ملف الموظف | أي مستخدم مسجّل | ✅ |
| 3 | PATCH | `/api/v1/tears/users/employee/update` | تعديل ملف الموظف | أي مستخدم مسجّل | ✅ |
| 4 | PATCH | `/api/v1/tears/users/customer/update` | تعديل ملف العميل | أي مستخدم مسجّل | ✅ |
| 5 | POST | `/api/v1/tears/users/change-phone/request` | طلب تغيير الجوال (newPhone كـ query) | أي مستخدم مسجّل | ⚠️ |
| 6 | POST | `/api/v1/tears/users/change-phone/confirm` | تأكيد تغيير الجوال (otp كـ query) | أي مستخدم مسجّل | ⚠️ |
| 7 | DELETE | `/api/v1/tears/users/delete/{userId}` | حذف أي مستخدم بمعرّفه مع سياراته – بلا فحص صلاحية | أي مستخدم مسجّل | ⛔ |
| 8 | POST | `/api/v1/tears/users/notifications` | تفعيل/إيقاف الإشعارات {"enabled": true\|false} | أي مستخدم مسجّل | ✅ |
| 9 | PUT | `/api/v1/tears/users/dev/make-admin/{userId}` | ترقية أي مستخدم إلى ADMIN – يكفي أي توكن | أي مستخدم مسجّل | ⛔ |

### GET /api/v1/tears/users/customer/profile

| البند | القيمة |
|---|---|
| الوظيفة | ملف العميل |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | view profile |
| المصدر | `UserController.java:25` |

### GET /api/v1/tears/users/employee/profile

| البند | القيمة |
|---|---|
| الوظيفة | ملف الموظف |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `UserController.java:30` |

### PATCH /api/v1/tears/users/employee/update

| البند | القيمة |
|---|---|
| الوظيفة | تعديل ملف الموظف |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`UpdateEmployeeProfileDTO`](DTO_AND_ENUM_REFERENCE.md#updateemployeeprofiledto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `firstName`: String<br>`middleName`: String<br>`lastName`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `UserController.java:35` |

### PATCH /api/v1/tears/users/customer/update

| البند | القيمة |
|---|---|
| الوظيفة | تعديل ملف العميل |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`UpdateProfileDTO`](DTO_AND_ENUM_REFERENCE.md#updateprofiledto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `firstName`: String<br>`middleName`: String<br>`lastName`: String<br>`dateOfBirth`: LocalDate<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار ACCOUNT_UPDATED |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | update profile |
| المصدر | `UserController.java:50` |

### POST /api/v1/tears/users/change-phone/request

| البند | القيمة |
|---|---|
| الوظيفة | طلب تغيير الجوال (newPhone كـ query) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | newPhone:String |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء (OTP ثابت) |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `UserController.java:60` |

### POST /api/v1/tears/users/change-phone/confirm

| البند | القيمة |
|---|---|
| الوظيفة | تأكيد تغيير الجوال (otp كـ query) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | otp:String |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `UserController.java:71` |

### DELETE /api/v1/tears/users/delete/{userId}

| البند | القيمة |
|---|---|
| الوظيفة | حذف أي مستخدم بمعرّفه مع سياراته – بلا فحص صلاحية |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | userId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: حذف |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `UserController.java:81` |

### POST /api/v1/tears/users/notifications

| البند | القيمة |
|---|---|
| الوظيفة | تفعيل/إيقاف الإشعارات {"enabled": true\|false} |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | `Map<String, Boolean>` – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `UserController.java:91` |

### PUT /api/v1/tears/users/dev/make-admin/{userId}

| البند | القيمة |
|---|---|
| الوظيفة | ترقية أي مستخدم إلى ADMIN – يكفي أي توكن |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | userId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `UserController.java:100` |

## السيارات Cars

المصدر: `src/main/java/org/example/tears/Controller/CarController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/cars/brands` | ماركات السيارات | عام (بدون توكن) | ✅ |
| 2 | GET | `/api/v1/tears/cars/brands/{brandId}/models` | موديلات ماركة | عام (بدون توكن) | ✅ |
| 3 | GET | `/api/v1/tears/cars/brands/search` | بحث الماركات | عام (بدون توكن) | ✅ |
| 4 | GET | `/api/v1/tears/cars/models/search` | بحث الموديلات | عام (بدون توكن) | ✅ |
| 5 | POST | `/api/v1/tears/cars/register/auto` | تسجيل سيارة من صورة الاستمارة (OCR/OpenAI) | CUSTOMER | ⚠️ |
| 6 | POST | `/api/v1/tears/cars/register/manual` | تسجيل سيارة يدويًا (multipart: حقول + صورة اختيارية) | CUSTOMER | ✅ |
| 7 | PATCH | `/api/v1/tears/cars/update/{carId}` | تعديل سيارة | CUSTOMER | ✅ |
| 8 | DELETE | `/api/v1/tears/cars/delete/{carId}` | حذف سيارة | CUSTOMER | ⚠️ |
| 9 | GET | `/api/v1/tears/cars/my-car` | سياراتي | CUSTOMER | ✅ |
| 10 | GET | `/api/v1/tears/cars/details/{carId}` | تفاصيل سيارة | CUSTOMER | ✅ |
| 11 | POST | `/api/v1/tears/cars/extract-owner` | استخراج اسم المالك من صورة الاستمارة | CUSTOMER | ⚠️ |

### GET /api/v1/tears/cars/brands

| البند | القيمة |
|---|---|
| الوظيفة | ماركات السيارات |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`OutCarBrandDTO`](DTO_AND_ENUM_REFERENCE.md#outcarbranddto)> |
| حقول الرد | `id`: Integer<br>`name`: String<br>`nameAr`: String<br>`logoPath`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | 🔹 GET all brands |
| المصدر | `CarController.java:36` |

### GET /api/v1/tears/cars/brands/{brandId}/models

| البند | القيمة |
|---|---|
| الوظيفة | موديلات ماركة |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | brandId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`OutCarModelDTO`](DTO_AND_ENUM_REFERENCE.md#outcarmodeldto)> |
| حقول الرد | `id`: Integer<br>`nameAr`: String<br>`name`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarController.java:41` |

### GET /api/v1/tears/cars/brands/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث الماركات |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | keyword:String (optional), sort:String (optional default=asc) |
| Request Body | — |
| Response 200 | List<[`OutCarBrandDTO`](DTO_AND_ENUM_REFERENCE.md#outcarbranddto)> |
| حقول الرد | `id`: Integer<br>`name`: String<br>`nameAr`: String<br>`logoPath`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarController.java:47` |

### GET /api/v1/tears/cars/models/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث الموديلات |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | brandId:Integer, keyword:String (optional), sort:String (optional default=asc) |
| Request Body | — |
| Response 200 | List<[`OutCarModelDTO`](DTO_AND_ENUM_REFERENCE.md#outcarmodeldto)> |
| حقول الرد | `id`: Integer<br>`nameAr`: String<br>`name`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarController.java:60` |

### POST /api/v1/tears/cars/register/auto

| البند | القيمة |
|---|---|
| الوظيفة | تسجيل سيارة من صورة الاستمارة (OCR/OpenAI) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | mileage:Integer (optional) |
| Multipart (multipart/form-data) | formImage:MultipartFile |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: car؛ ملف في uploads/forms؛ إشعار CAR_ADDED؛ WS /topic/cars |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | -------------------------------------------------------------- 🧩 1) التسجيل التلقائي من الاستمارة (OCR) -------------------------------------------------------------- |
| المصدر | `CarController.java:81` |

### POST /api/v1/tears/cars/register/manual

| البند | القيمة |
|---|---|
| الوظيفة | تسجيل سيارة يدويًا (multipart: حقول + صورة اختيارية) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | carYear:Integer, plateNumberArabic:String, plateNumberEnglish:String (optional), mileage:Integer, brandId:Integer, modelId:Integer |
| Multipart (multipart/form-data) | formImage:MultipartFile (optional) |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملف؛ إشعار CAR_ADDED؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | -------------------------------------------------------------- 🧩 2) التسجيل اليدوي -------------------------------------------------------------- |
| المصدر | `CarController.java:98` |

### PATCH /api/v1/tears/cars/update/{carId}

| البند | القيمة |
|---|---|
| الوظيفة | تعديل سيارة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | carId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`InpCarDto`](DTO_AND_ENUM_REFERENCE.md#inpcardto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carYear`: Integer<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`mileage`: Integer<br>`brandId`: Integer<br>`modelId`: Integer<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarController.java:158` |

### DELETE /api/v1/tears/cars/delete/{carId}

| البند | القيمة |
|---|---|
| الوظيفة | حذف سيارة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | carId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `CarController.java:170` |

### GET /api/v1/tears/cars/my-car

| البند | القيمة |
|---|---|
| الوظيفة | سياراتي |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`OutMyCarDTO`](DTO_AND_ENUM_REFERENCE.md#outmycardto)> |
| حقول الرد | `carId`: Integer<br>`plateNumberArabic`: String<br>`brandNameAr`: String<br>`modelNameAr`: String<br>`carYear`: Integer<br>`carImage`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | جلب كل سيارات المستخدم |
| المصدر | `CarController.java:179` |

### GET /api/v1/tears/cars/details/{carId}

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل سيارة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | carId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarController.java:186` |

### POST /api/v1/tears/cars/extract-owner

| البند | القيمة |
|---|---|
| الوظيفة | استخراج اسم المالك من صورة الاستمارة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Multipart (multipart/form-data) | formImage:MultipartFile |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | خدمة خارجية (OCR/OpenAI) |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `CarController.java:197` |

## المواقع Locations

المصدر: `src/main/java/org/example/tears/Controller/LocationController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/location/add` | إضافة موقع | CUSTOMER | ✅ |
| 2 | PATCH | `/api/v1/tears/location/locations/{locationId}` | تعديل موقع | CUSTOMER | ✅ |
| 3 | DELETE | `/api/v1/tears/location/delete/{locationId}` | حذف موقع | CUSTOMER | ✅ |

### POST /api/v1/tears/location/add

| البند | القيمة |
|---|---|
| الوظيفة | إضافة موقع |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`LocationDto`](DTO_AND_ENUM_REFERENCE.md#locationdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `id`: Integer<br>`lat`: Double<br>`lng`: Double<br>`address`: String<br>`title`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS /topic/locations |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `LocationController.java:19` |

### PATCH /api/v1/tears/location/locations/{locationId}

| البند | القيمة |
|---|---|
| الوظيفة | تعديل موقع |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | locationId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`LocationDto`](DTO_AND_ENUM_REFERENCE.md#locationdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `id`: Integer<br>`lat`: Double<br>`lng`: Double<br>`address`: String<br>`title`: String<br> |
| Response 200 | [`OutLocationDto`](DTO_AND_ENUM_REFERENCE.md#outlocationdto) |
| حقول الرد | `id`: Integer<br>`lat`: Double<br>`lng`: Double<br>`address`: String<br>`title`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `LocationController.java:30` |

### DELETE /api/v1/tears/location/delete/{locationId}

| البند | القيمة |
|---|---|
| الوظيفة | حذف موقع |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | locationId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `LocationController.java:41` |

## طلبات الصيانة للعميل Service Requests

المصدر: `src/main/java/org/example/tears/Controller/CarServiceRequestController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/service-request/preview` | سعر الخدمة قبل الإنشاء | CUSTOMER | ✅ |
| 2 | POST | `/api/v1/tears/service-request/create` | ينشئ طلبًا مباشرة بدون أي دفع (مسار قديم) | CUSTOMER | ⛔ |
| 3 | GET | `/api/v1/tears/service-request/availability` | المواعيد المتاحة ليوم (date=yyyy-MM-dd) | عام (بدون توكن) | ✅ |
| 4 | GET | `/api/v1/tears/service-request/availability/all` | كل المواعيد المتاحة | CUSTOMER | ✅ |
| 5 | GET | `/api/v1/tears/service-request/services` | أنواع الخدمات وأسعارها | CUSTOMER | ✅ |
| 6 | GET | `/api/v1/tears/service-request/my-locations` | مواقعي المحفوظة | CUSTOMER | ✅ |
| 7 | PATCH | `/api/v1/tears/service-request/update/{requestId}` | تعديل طلب قبل الدفع فقط | CUSTOMER | ⚠️ |
| 8 | GET | `/api/v1/tears/service-request/{id}/received-image` | صور استلام السيارة | CUSTOMER | ✅ |
| 9 | GET | `/api/v1/tears/service-request/warranty/{warrantyId}/images` | صور طلب الضمان | CUSTOMER | ✅ |
| 10 | GET | `/api/v1/tears/service-request/my` | طلباتي | CUSTOMER | ✅ |
| 11 | GET | `/api/v1/tears/service-request/my/current` | طلباتي الحالية (شاشة «الطلبات الحالية») | CUSTOMER | ✅ |
| 12 | GET | `/api/v1/tears/service-request/my/past` | طلباتي السابقة | CUSTOMER | ✅ |
| 13 | GET | `/api/v1/tears/service-request/my-request/details/{requestId}` | تفاصيل طلب للعميل | CUSTOMER | ✅ |
| 14 | POST | `/api/v1/tears/service-request/cancel/{requestId}` | إلغاء الطلب قبل استلام السيارة؛ الاسترداد للمحفظة | CUSTOMER | ✅ |
| 15 | POST | `/api/v1/tears/service-request/review/{requestId}` | تقييم الطلب بعد التسليم | CUSTOMER | ✅ |

### POST /api/v1/tears/service-request/preview

| البند | القيمة |
|---|---|
| الوظيفة | سعر الخدمة قبل الإنشاء |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`PreviewRequestDto`](DTO_AND_ENUM_REFERENCE.md#previewrequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `serviceOption`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:36` |

### POST /api/v1/tears/service-request/create

| البند | القيمة |
|---|---|
| الوظيفة | ينشئ طلبًا مباشرة بدون أي دفع (مسار قديم) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateRequestStepDto`](DTO_AND_ENUM_REFERENCE.md#createrequeststepdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carId`: Integer<br>`serviceOption`: String **مطلوب**<br>`hydraulicTruck`: boolean<br>`problemDescription`: String **مطلوب**<br>`locationId`: Integer<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`couponCode`: String<br>`paymentMethod`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: طلب غير مدفوع |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:41` |

### GET /api/v1/tears/service-request/availability

| البند | القيمة |
|---|---|
| الوظيفة | المواعيد المتاحة ليوم (date=yyyy-MM-dd) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | date:LocalDate |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:51` |

### GET /api/v1/tears/service-request/availability/all

| البند | القيمة |
|---|---|
| الوظيفة | كل المواعيد المتاحة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:60` |

### GET /api/v1/tears/service-request/services

| البند | القيمة |
|---|---|
| الوظيفة | أنواع الخدمات وأسعارها |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:68` |

### GET /api/v1/tears/service-request/my-locations

| البند | القيمة |
|---|---|
| الوظيفة | مواقعي المحفوظة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:73` |

### PATCH /api/v1/tears/service-request/update/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | تعديل طلب قبل الدفع فقط |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`UpdateRequestDto`](DTO_AND_ENUM_REFERENCE.md#updaterequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carId`: Integer<br>`serviceOption`: String<br>`hydraulicTruck`: Boolean<br>`problemDescription`: String<br>`locationId`: Integer<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`couponCode`: String<br>`paymentMethod`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:78` |

### GET /api/v1/tears/service-request/{id}/received-image

| البند | القيمة |
|---|---|
| الوظيفة | صور استلام السيارة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:90` |

### GET /api/v1/tears/service-request/warranty/{warrantyId}/images

| البند | القيمة |
|---|---|
| الوظيفة | صور طلب الضمان |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | warrantyId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:101` |

### GET /api/v1/tears/service-request/my

| البند | القيمة |
|---|---|
| الوظيفة | طلباتي |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`RequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#requestresponsedto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`totalPrice`: Double<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`hydraulicTruck`: boolean<br>`paymentMethod`: String<br>`paymentStatus`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`location`: LocationDto<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`couponValid`: Boolean<br>`pricingMessage`: String<br>`amountPaid`: Double<br>`amountPaidHalalah`: Integer<br>`initialPaymentMethod`: String<br>`initialPaymentStatus`: String<br>`remainingAmount`: Double<br>`nextPaymentMethod`: String<br>`nextPaymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | Get my requests |
| المصدر | `CarServiceRequestController.java:122` |

### GET /api/v1/tears/service-request/my/current

| البند | القيمة |
|---|---|
| الوظيفة | طلباتي الحالية (شاشة «الطلبات الحالية») |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`CurrentRequestDto`](DTO_AND_ENUM_REFERENCE.md#currentrequestdto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`serviceName`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyId`: Integer<br>`warrantyReason`: WarrantyReason (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR)<br>`warrantyStatus`: WarrantyCustomerStatus (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED)<br>`warrantyEligibility`: WarrantyEligibilityStatus (PENDING_REVIEW, NOT_COVERED, COVERED)<br>`requestState`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:131` |

### GET /api/v1/tears/service-request/my/past

| البند | القيمة |
|---|---|
| الوظيفة | طلباتي السابقة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`RequestHistoryDto`](DTO_AND_ENUM_REFERENCE.md#requesthistorydto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`serviceName`: String<br>`carId`: Integer<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`brandNameAr`: String<br>`modelNameAr`: String<br>`carYear`: Integer<br>`carImage`: String<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`totalPrice`: Double<br>`canReview`: Boolean<br>`reviewed`: Boolean<br>`warrantyRequest`: Boolean<br>`warrantyId`: Integer<br>`warrantyReason`: WarrantyReason (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR)<br>`warrantyStatus`: WarrantyCustomerStatus (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED)<br>`warrantyEligibility`: WarrantyEligibilityStatus (PENDING_REVIEW, NOT_COVERED, COVERED)<br>`warrantyExpiryDate`: LocalDate<br>`warrantyRemainingDays`: Long<br>`underWarranty`: Boolean<br>`customerStatus`: String<br>`requestState`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:141` |

### GET /api/v1/tears/service-request/my-request/details/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل طلب للعميل |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:151` |

### POST /api/v1/tears/service-request/cancel/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | إلغاء الطلب قبل استلام السيارة؛ الاسترداد للمحفظة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`CancelRequestDto`](DTO_AND_ENUM_REFERENCE.md#cancelrequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `reason`: CancelReason (PRICE_NOT_SUITABLE, SUPPORT_NOT_RESPONDING, REQUEST_DELAYED, CHANGED_MY_MIND, OTHER)<br>`otherReason`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ معاملة محفظة REFUND؛ إشعار REQUEST_CANCELLED؛ WS past-orders و availability |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:168` |

### POST /api/v1/tears/service-request/review/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | تقييم الطلب بعد التسليم |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`RequestReviewDto`](DTO_AND_ENUM_REFERENCE.md#requestreviewdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `rating`: Integer<br>`comment`: String<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CarServiceRequestController.java:193` |

## تقارير وموافقات ودفعات وضمان العميل Customer Requests

المصدر: `src/main/java/org/example/tears/Controller/CustomerRequestController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/customer/requests/my` | طلباتي (نسخة أخرى) | CUSTOMER | ↩️ |
| 2 | GET | `/api/v1/tears/customer/requests/requests/{reportId}/report/download` | تنزيل تقرير (مسار قديم) | CUSTOMER | ↩️ |
| 3 | GET | `/api/v1/tears/customer/requests/reports/{reportId}/download` | تنزيل إصدار تقرير PDF | CUSTOMER | ✅ |
| 4 | GET | `/api/v1/tears/customer/requests/reports/{reportId}/preview` | معاينة إصدار تقرير | CUSTOMER | ✅ |
| 5 | GET | `/api/v1/tears/customer/requests/{requestId}/timeline` | الخط الزمني للطلب | CUSTOMER | ✅ |
| 6 | GET | `/api/v1/tears/customer/requests/requests/{reportId}/report` | معاينة تقرير (مسار قديم) | CUSTOMER | ↩️ |
| 7 | GET | `/api/v1/tears/customer/requests/reports` | تقاريري (فلترة بحالة الموافقة) | CUSTOMER | ✅ |
| 8 | POST | `/api/v1/tears/customer/requests/{requestId}/final-payment` | إنشاء رابط دفع (فاتورة Moyasar) للقطع المعتمدة مع كوبون | CUSTOMER | ⚠️ |
| 9 | GET | `/api/v1/tears/customer/requests/{requestId}/final-payment/preview` | معاينة مبلغ القطع المعتمدة غير المدفوعة (مع كوبون اختياري) | CUSTOMER | ✅ |
| 10 | POST | `/api/v1/tears/customer/requests/{requestId}/final-payment/{paymentIntentId}/cancel` | إلغاء محاولة دفع قطع غير مدفوعة | CUSTOMER | ✅ |
| 11 | GET | `/api/v1/tears/customer/requests/{requestId}/approval` | تقرير الموافقة الحالي (القطع وقراراتها) | CUSTOMER | ✅ |
| 12 | GET | `/api/v1/tears/customer/requests/reports/{reportId}/approval` | تقرير موافقة لإصدار محدد | CUSTOMER | ✅ |
| 13 | GET | `/api/v1/tears/customer/requests/{requestId}/approval/summary` | ملخص الموافقة والدفع | CUSTOMER | ✅ |
| 14 | PUT | `/api/v1/tears/customer/requests/{requestId}/reports/{reportId}/parts/{partId}/decision` | قرار العميل لقطعة واحدة (موافقة/رفض) | CUSTOMER | ✅ |
| 15 | PUT | `/api/v1/tears/customer/requests/{requestId}/reports/{reportId}/parts/decisions` | قرارات لعدة قطع دفعة واحدة | CUSTOMER | ✅ |
| 16 | GET | `/api/v1/tears/customer/requests/{requestId}/approval/history` | سجل قرارات ودفعات العميل | CUSTOMER | ✅ |
| 17 | POST | `/api/v1/tears/customer/requests/{requestId}/final-payment/discount-preview` | معاينة خصم كوبون دفعة التقرير | CUSTOMER | ✅ |
| 18 | PUT | `/api/v1/tears/customer/requests/{requestId}/reject` | رفض التقرير مع سبب | CUSTOMER | ✅ |
| 19 | PUT | `/api/v1/tears/customer/requests/{requestId}/modify` | طلب تعديل التقرير | CUSTOMER | ✅ |
| 20 | PUT | `/api/v1/tears/customer/requests/{requestId}/delivery` | تحديد موعد وطريقة التسليم | CUSTOMER | ✅ |
| 21 | POST | `/api/v1/tears/customer/requests/{requestId}/warranty` | طلب ضمان (multipart: dto نص JSON + images) | CUSTOMER | ✅ |
| 22 | GET | `/api/v1/tears/customer/requests/warranty` | طلبات الضمان الخاصة بي | CUSTOMER | ✅ |
| 23 | GET | `/api/v1/tears/customer/requests/warranty/{id}/details` | تفاصيل طلب ضمان | CUSTOMER | ✅ |

### GET /api/v1/tears/customer/requests/my

| البند | القيمة |
|---|---|
| الوظيفة | طلباتي (نسخة أخرى) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`RequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#requestresponsedto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`totalPrice`: Double<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`hydraulicTruck`: boolean<br>`paymentMethod`: String<br>`paymentStatus`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`location`: LocationDto<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`couponValid`: Boolean<br>`pricingMessage`: String<br>`amountPaid`: Double<br>`amountPaidHalalah`: Integer<br>`initialPaymentMethod`: String<br>`initialPaymentStatus`: String<br>`remainingAmount`: Double<br>`nextPaymentMethod`: String<br>`nextPaymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ↩️ مسار قديم يوجد بديله |
| اختبار | — |
| تعليق في الكود | طلباتي |
| المصدر | `CustomerRequestController.java:38` |

### GET /api/v1/tears/customer/requests/requests/{reportId}/report/download

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل تقرير (مسار قديم) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف |
| الحالة | ↩️ مسار قديم يوجد بديله |
| اختبار | — |
| المصدر | `CustomerRequestController.java:48` |

### GET /api/v1/tears/customer/requests/reports/{reportId}/download

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل إصدار تقرير PDF |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CustomerRequestController.java:62` |

### GET /api/v1/tears/customer/requests/reports/{reportId}/preview

| البند | القيمة |
|---|---|
| الوظيفة | معاينة إصدار تقرير |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CustomerRequestController.java:74` |

### GET /api/v1/tears/customer/requests/{requestId}/timeline

| البند | القيمة |
|---|---|
| الوظيفة | الخط الزمني للطلب |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`CustomerRequestTimelineItemDto`](DTO_AND_ENUM_REFERENCE.md#customerrequesttimelineitemdto)> |
| حقول الرد | `itemType`: String<br>`title`: String<br>`status`: String<br>`description`: String<br>`date`: LocalDateTime<br>`completed`: Boolean<br>`current`: Boolean<br>`reportId`: Integer<br>`reportName`: String<br>`reportNumber`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`fileUrl`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:90` |

### GET /api/v1/tears/customer/requests/requests/{reportId}/report

| البند | القيمة |
|---|---|
| الوظيفة | معاينة تقرير (مسار قديم) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ↩️ مسار قديم يوجد بديله |
| اختبار | — |
| المصدر | `CustomerRequestController.java:102` |

### GET /api/v1/tears/customer/requests/reports

| البند | القيمة |
|---|---|
| الوظيفة | تقاريري (فلترة بحالة الموافقة) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | status:ReportApprovalFilter (optional default=ALL) |
| Request Body | — |
| Response 200 | List<[`CustomerReportCardDto`](DTO_AND_ENUM_REFERENCE.md#customerreportcarddto)> |
| حقول الرد | `requestId`: Integer<br>`reportId`: Integer<br>`reportNumber`: String<br>`reportName`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`fileUrl`: String<br>`orderNumber`: String<br>`serviceType`: String<br>`reportStatus`: CustomerReportStatus (PENDING, APPROVED, REJECTED, UNKNOWN)<br>`requestState`: RequestState (ACTIVE, COMPLETED, CANCELLED)<br>`reportDate`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:120` |

### POST /api/v1/tears/customer/requests/{requestId}/final-payment

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء رابط دفع (فاتورة Moyasar) للقطع المعتمدة مع كوبون |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`FinalPaymentCouponDto`](DTO_AND_ENUM_REFERENCE.md#finalpaymentcoupondto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `couponCode`: String **مطلوب**<br> |
| Response 200 | [`CheckoutResponse`](DTO_AND_ENUM_REFERENCE.md#checkoutresponse) |
| حقول الرد | `paymentIntentId`: String<br>`invoiceId`: String<br>`checkoutUrl`: String<br>`amount`: Integer<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: محاولة دفع |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `CustomerRequestController.java:137` |

### GET /api/v1/tears/customer/requests/{requestId}/final-payment/preview

| البند | القيمة |
|---|---|
| الوظيفة | معاينة مبلغ القطع المعتمدة غير المدفوعة (مع كوبون اختياري) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | couponCode:String (optional) |
| Request Body | — |
| Response 200 | [`PartPaymentPreviewDto`](DTO_AND_ENUM_REFERENCE.md#partpaymentpreviewdto) |
| حقول الرد | `requestId`: Integer<br>`reportId`: Integer<br>`reportVersion`: Integer<br>`parts`: List<PartApprovalItemDto><br>`subtotal`: Double<br>`discount`: Double<br>`vat`: Double<br>`total`: Double<br>`couponDiscount`: Double<br>`payable`: Double<br>`payableHalalah`: Integer<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | معاينة مبلغ الدفع للقطع المعتمدة غير المدفوعة (كوبون الدفع اختياري) |
| المصدر | `CustomerRequestController.java:152` |

### POST /api/v1/tears/customer/requests/{requestId}/final-payment/{paymentIntentId}/cancel

| البند | القيمة |
|---|---|
| الوظيفة | إلغاء محاولة دفع قطع غير مدفوعة |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, paymentIntentId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إلغاء محاولة دفع قائمة (القطع تبقى غير مدفوعة) |
| المصدر | `CustomerRequestController.java:162` |

### GET /api/v1/tears/customer/requests/{requestId}/approval

| البند | القيمة |
|---|---|
| الوظيفة | تقرير الموافقة الحالي (القطع وقراراتها) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`PartApprovalReportDto`](DTO_AND_ENUM_REFERENCE.md#partapprovalreportdto) |
| حقول الرد | `requestId`: Integer<br>`orderNumber`: String<br>`reportId`: Integer<br>`reportNumber`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`pricingCycleNumber`: Integer<br>`sentAt`: LocalDateTime<br>`parts`: List<PartApprovalItemDto><br>`summary`: PartApprovalSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | آخر تقرير مرسل بقطعه: قرار كل قطعة وحالة سدادها + الملخص |
| المصدر | `CustomerRequestController.java:175` |

### GET /api/v1/tears/customer/requests/reports/{reportId}/approval

| البند | القيمة |
|---|---|
| الوظيفة | تقرير موافقة لإصدار محدد |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`PartApprovalReportDto`](DTO_AND_ENUM_REFERENCE.md#partapprovalreportdto) |
| حقول الرد | `requestId`: Integer<br>`orderNumber`: String<br>`reportId`: Integer<br>`reportNumber`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`pricingCycleNumber`: Integer<br>`sentAt`: LocalDateTime<br>`parts`: List<PartApprovalItemDto><br>`summary`: PartApprovalSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إصدار محدد (للسجل) |
| المصدر | `CustomerRequestController.java:185` |

### GET /api/v1/tears/customer/requests/{requestId}/approval/summary

| البند | القيمة |
|---|---|
| الوظيفة | ملخص الموافقة والدفع |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`PartApprovalSummaryDto`](DTO_AND_ENUM_REFERENCE.md#partapprovalsummarydto) |
| حقول الرد | `requestId`: Integer<br>`reportId`: Integer<br>`reportVersion`: Integer<br>`pricingCycleNumber`: Integer<br>`currentReport`: Boolean<br>`decisionStatus`: ReportDecisionStatus (AWAITING_DECISION, PARTIALLY_DECIDED, ALL_APPROVED, ALL_REJECTED, MIXED)<br>`totalParts`: Integer<br>`approvedCount`: Integer<br>`rejectedCount`: Integer<br>`pendingCount`: Integer<br>`paidCount`: Integer<br>`paymentInProgressCount`: Integer<br>`approvedUnpaidCount`: Integer<br>`dueSubtotal`: Double<br>`dueDiscount`: Double<br>`dueVat`: Double<br>`amountDue`: Double<br>`readyForRepair`: Boolean<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:194` |

### PUT /api/v1/tears/customer/requests/{requestId}/reports/{reportId}/parts/{partId}/decision

| البند | القيمة |
|---|---|
| الوظيفة | قرار العميل لقطعة واحدة (موافقة/رفض) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, reportId:Integer, partId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`PartDecisionInputDto`](DTO_AND_ENUM_REFERENCE.md#partdecisioninputdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `partId`: Integer<br>`decision`: PartDecision (APPROVED, REJECTED) **مطلوب**<br>`note`: String @Size(max = 500)<br> |
| Response 200 | [`PartApprovalReportDto`](DTO_AND_ENUM_REFERENCE.md#partapprovalreportdto) |
| حقول الرد | `requestId`: Integer<br>`orderNumber`: String<br>`reportId`: Integer<br>`reportNumber`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`pricingCycleNumber`: Integer<br>`sentAt`: LocalDateTime<br>`parts`: List<PartApprovalItemDto><br>`summary`: PartApprovalSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | قرار قطعة واحدة |
| المصدر | `CustomerRequestController.java:204` |

### PUT /api/v1/tears/customer/requests/{requestId}/reports/{reportId}/parts/decisions

| البند | القيمة |
|---|---|
| الوظيفة | قرارات لعدة قطع دفعة واحدة |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, reportId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`PartDecisionsInputDto`](DTO_AND_ENUM_REFERENCE.md#partdecisionsinputdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `decisions`: List<PartDecisionInputDto> **مطلوب**<br> |
| Response 200 | [`PartApprovalReportDto`](DTO_AND_ENUM_REFERENCE.md#partapprovalreportdto) |
| حقول الرد | `requestId`: Integer<br>`orderNumber`: String<br>`reportId`: Integer<br>`reportNumber`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`pricingCycleNumber`: Integer<br>`sentAt`: LocalDateTime<br>`parts`: List<PartApprovalItemDto><br>`summary`: PartApprovalSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | قرارات عدة قطع دفعة واحدة (كلها أو لا شيء) |
| المصدر | `CustomerRequestController.java:217` |

### GET /api/v1/tears/customer/requests/{requestId}/approval/history

| البند | القيمة |
|---|---|
| الوظيفة | سجل قرارات ودفعات العميل |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`CustomerApprovalHistoryDto`](DTO_AND_ENUM_REFERENCE.md#customerapprovalhistorydto) |
| حقول الرد | `requestId`: Integer<br>`reports`: List<PartApprovalReportDto><br>`decisionLog`: List<PartDecisionHistoryDto><br>`payments`: List<PartPaymentHistoryDto><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | سجل القرارات والمدفوعات لكل الإصدارات |
| المصدر | `CustomerRequestController.java:229` |

### POST /api/v1/tears/customer/requests/{requestId}/final-payment/discount-preview

| البند | القيمة |
|---|---|
| الوظيفة | معاينة خصم كوبون دفعة التقرير |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`FinalPaymentCouponDto`](DTO_AND_ENUM_REFERENCE.md#finalpaymentcoupondto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `couponCode`: String **مطلوب**<br> |
| Response 200 | [`CouponCalculationResponse`](DTO_AND_ENUM_REFERENCE.md#couponcalculationresponse) |
| حقول الرد | `couponValid`: Boolean<br>`message`: String<br>`originalPrice`: Double<br>`vatAmount`: Double<br>`priceBeforeVat`: Double<br>`discountAmount`: Double<br>`finalPrice`: Double<br>`messageKey`: String<br>`messageAr`: String<br>`messageEn`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:238` |

### PUT /api/v1/tears/customer/requests/{requestId}/reject

| البند | القيمة |
|---|---|
| الوظيفة | رفض التقرير مع سبب |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`RejectReportDto`](DTO_AND_ENUM_REFERENCE.md#rejectreportdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `customerNote`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار للموظف؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:260` |

### PUT /api/v1/tears/customer/requests/{requestId}/modify

| البند | القيمة |
|---|---|
| الوظيفة | طلب تعديل التقرير |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`CustomerModifyReportDto`](DTO_AND_ENUM_REFERENCE.md#customermodifyreportdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `parts`: List<CustomerPartDto><br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ تذكرة/إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:281` |

### PUT /api/v1/tears/customer/requests/{requestId}/delivery

| البند | القيمة |
|---|---|
| الوظيفة | تحديد موعد وطريقة التسليم |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`DeliveryRequestDto`](DTO_AND_ENUM_REFERENCE.md#deliveryrequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `locationId`: Integer **مطلوب**<br>`deliveryDate`: LocalDate **مطلوب**<br>`deliveryTime`: LocalTime **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:300` |

### POST /api/v1/tears/customer/requests/{requestId}/warranty

| البند | القيمة |
|---|---|
| الوظيفة | طلب ضمان (multipart: dto نص JSON + images) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Multipart (multipart/form-data) | dto:String, images:List<MultipartFile> (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملفات؛ إشعار WARRANTY_CREATED؛ إشعار الإدارة؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:321` |

### GET /api/v1/tears/customer/requests/warranty

| البند | القيمة |
|---|---|
| الوظيفة | طلبات الضمان الخاصة بي |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`WarrantyResponseDto`](DTO_AND_ENUM_REFERENCE.md#warrantyresponsedto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`warrantyReason`: WarrantyReason (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR)<br>`warrantyEligibility`: WarrantyEligibilityStatus (PENDING_REVIEW, NOT_COVERED, COVERED)<br>`customerStatus`: WarrantyCustomerStatus (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED)<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:354` |

### GET /api/v1/tears/customer/requests/warranty/{id}/details

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل طلب ضمان |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole(CUSTOMER))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`WarrantyDetailsDto`](DTO_AND_ENUM_REFERENCE.md#warrantydetailsdto) |
| حقول الرد | `id`: Integer<br>`requestId`: Integer<br>`orderNumber`: String<br>`warrantyReason`: WarrantyReason (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR)<br>`serviceOption`: String<br>`description`: String<br>`status`: WarrantyCustomerStatus (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED)<br>`rejectReason`: String<br>`createdAt`: LocalDateTime<br>`customerName`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`receivingLocation`: LocationDto<br>`receivingDate`: LocalDate<br>`receivingTime`: LocalTime<br>`deliveryLocation`: LocationDto<br>`deliveryDate`: LocalDate<br>`deliveryTime`: LocalTime<br>`canChooseReceivingAppointment`: boolean<br>`canChooseDeliveryAppointment`: boolean<br>`vehicleReceived`: boolean<br>`warrantyDescription`: String<br>`images`: List<WarrantyImageResponseDto><br>`timeline`: List<CustomerWarrantyStatusHistoryDto><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CustomerRequestController.java:366` |

## الدفع و Moyasar Payments

المصدر: `src/main/java/org/example/tears/Controller/PaymentIntentController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/payment/checkout` | الدفعة الأولى عبر صفحة فاتورة Moyasar (رابط checkoutUrl) | CUSTOMER | ⚠️ |
| 2 | POST | `/api/v1/tears/payment/moyasar/callback` | Callback فاتورة Moyasar للدفعة الأولى (للخادم فقط) | عام (بدون توكن) | 🔧 |
| 3 | GET | `/api/v1/tears/payment/intent/{paymentIntentId}/result` | نتيجة محاولة دفع (للتحقق بعد العودة من صفحة الدفع) | CUSTOMER | ✅ |
| 4 | POST | `/api/v1/tears/payment/wallet/pay-request` | إنشاء الطلب ودفع الدفعة الأولى من المحفظة | CUSTOMER | ✅ |
| 5 | POST | `/api/v1/tears/payment/requests/{requestId}/final-payment` | رابط دفع القطع المعتمدة عبر فاتورة Moyasar | CUSTOMER | ⚠️ |
| 6 | POST | `/api/v1/tears/payment/final/callback` | Callback فاتورة Moyasar لدفعة القطع (للخادم فقط) | عام (بدون توكن) | 🔧 |
| 7 | POST | `/api/v1/tears/payment/mobile/prepare` | تحضير الدفعة الأولى لـ Moyasar SDK (أو تأكيد مباشر بكوبون 100%) | CUSTOMER | ✅ |
| 8 | POST | `/api/v1/tears/payment/mobile/confirm` | تأكيد الدفعة الأولى بعد نجاحها في Moyasar SDK | CUSTOMER | ✅ |
| 9 | POST | `/api/v1/tears/payment/webhook` | Webhook من Moyasar (للخادم فقط، يتحقق من secret_token) | عام (بدون توكن) | 🔧 |
| 10 | POST | `/api/v1/tears/payment/mobile/final/confirm` | تأكيد دفعة القطع بعد نجاحها في Moyasar SDK | CUSTOMER | ✅ |
| 11 | POST | `/api/v1/tears/payment/mobile/final/prepare/{requestId}` | تحضير دفعة القطع لـ Moyasar SDK (كوبون اختياري؛ 100% = PAID مباشرة) | CUSTOMER | ✅ |
| 12 | GET | `/api/v1/tears/payment/success` | صفحة نصية بعد نجاح الدفع في المتصفح (لا تعني نجاح الدفع) | عام (بدون توكن) | 🔧 |
| 13 | GET | `/api/v1/tears/payment/cancel` | صفحة نصية بعد الإلغاء في المتصفح | عام (بدون توكن) | 🔧 |

### POST /api/v1/tears/payment/checkout

| البند | القيمة |
|---|---|
| الوظيفة | الدفعة الأولى عبر صفحة فاتورة Moyasar (رابط checkoutUrl) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateRequestStepDto`](DTO_AND_ENUM_REFERENCE.md#createrequeststepdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carId`: Integer<br>`serviceOption`: String **مطلوب**<br>`hydraulicTruck`: boolean<br>`problemDescription`: String **مطلوب**<br>`locationId`: Integer<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`couponCode`: String<br>`paymentMethod`: String<br> |
| Response 200 | [`CheckoutResponse`](DTO_AND_ENUM_REFERENCE.md#checkoutresponse) |
| حقول الرد | `paymentIntentId`: String<br>`invoiceId`: String<br>`checkoutUrl`: String<br>`amount`: Integer<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: محاولة دفع؛ استدعاء Moyasar |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `PaymentIntentController.java:21` |

### POST /api/v1/tears/payment/moyasar/callback

| البند | القيمة |
|---|---|
| الوظيفة | Callback فاتورة Moyasar للدفعة الأولى (للخادم فقط) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | `Map<String, Object>` – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| Response 200 | `String` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إنشاء الطلب؛ إشعارات؛ WS |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:31` |

### GET /api/v1/tears/payment/intent/{paymentIntentId}/result

| البند | القيمة |
|---|---|
| الوظيفة | نتيجة محاولة دفع (للتحقق بعد العودة من صفحة الدفع) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | paymentIntentId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`RequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#requestresponsedto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`totalPrice`: Double<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`hydraulicTruck`: boolean<br>`paymentMethod`: String<br>`paymentStatus`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`location`: LocationDto<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`couponValid`: Boolean<br>`pricingMessage`: String<br>`amountPaid`: Double<br>`amountPaidHalalah`: Integer<br>`initialPaymentMethod`: String<br>`initialPaymentStatus`: String<br>`remainingAmount`: Double<br>`nextPaymentMethod`: String<br>`nextPaymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PaymentIntentController.java:38` |

### POST /api/v1/tears/payment/wallet/pay-request

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء الطلب ودفع الدفعة الأولى من المحفظة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateRequestStepDto`](DTO_AND_ENUM_REFERENCE.md#createrequeststepdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carId`: Integer<br>`serviceOption`: String **مطلوب**<br>`hydraulicTruck`: boolean<br>`problemDescription`: String **مطلوب**<br>`locationId`: Integer<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`couponCode`: String<br>`paymentMethod`: String<br> |
| Response 200 | [`RequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#requestresponsedto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`totalPrice`: Double<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`hydraulicTruck`: boolean<br>`paymentMethod`: String<br>`paymentStatus`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`location`: LocationDto<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`couponValid`: Boolean<br>`pricingMessage`: String<br>`amountPaid`: Double<br>`amountPaidHalalah`: Integer<br>`initialPaymentMethod`: String<br>`initialPaymentStatus`: String<br>`remainingAmount`: Double<br>`nextPaymentMethod`: String<br>`nextPaymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: طلب + معاملة PAYMENT؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:48` |

### POST /api/v1/tears/payment/requests/{requestId}/final-payment

| البند | القيمة |
|---|---|
| الوظيفة | رابط دفع القطع المعتمدة عبر فاتورة Moyasar |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | couponCode:String (optional) |
| Request Body | — |
| Response 200 | [`CheckoutResponse`](DTO_AND_ENUM_REFERENCE.md#checkoutresponse) |
| حقول الرد | `paymentIntentId`: String<br>`invoiceId`: String<br>`checkoutUrl`: String<br>`amount`: Integer<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ Moyasar |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `PaymentIntentController.java:58` |

### POST /api/v1/tears/payment/final/callback

| البند | القيمة |
|---|---|
| الوظيفة | Callback فاتورة Moyasar لدفعة القطع (للخادم فقط) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | `Map<String,Object>` – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| Response 200 | `String` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعارات؛ WS |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:73` |

### POST /api/v1/tears/payment/mobile/prepare

| البند | القيمة |
|---|---|
| الوظيفة | تحضير الدفعة الأولى لـ Moyasar SDK (أو تأكيد مباشر بكوبون 100%) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateRequestStepDto`](DTO_AND_ENUM_REFERENCE.md#createrequeststepdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carId`: Integer<br>`serviceOption`: String **مطلوب**<br>`hydraulicTruck`: boolean<br>`problemDescription`: String **مطلوب**<br>`locationId`: Integer<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`couponCode`: String<br>`paymentMethod`: String<br> |
| Response 200 | [`MobilePaymentResponse`](DTO_AND_ENUM_REFERENCE.md#mobilepaymentresponse) |
| حقول الرد | `orderId`: Integer<br>`paymentAttemptId`: Integer<br>`givenId`: String<br>`amount`: Integer<br>`currency`: String<br>`description`: String<br>`paymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: محاولة دفع صالحة 10 دقائق |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:83` |

### POST /api/v1/tears/payment/mobile/confirm

| البند | القيمة |
|---|---|
| الوظيفة | تأكيد الدفعة الأولى بعد نجاحها في Moyasar SDK |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ConfirmMobilePaymentRequest`](DTO_AND_ENUM_REFERENCE.md#confirmmobilepaymentrequest) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `paymentAttemptId`: Integer<br>`paymentId`: String<br> |
| Response 200 | [`ConfirmMobilePaymentResponse`](DTO_AND_ENUM_REFERENCE.md#confirmmobilepaymentresponse) |
| حقول الرد | `requestId`: Integer<br>`orderNumber`: String<br>`paymentIntentId`: Integer<br>`requestStatus`: String<br>`serviceOption`: String<br>`location`: String<br>`appointmentDate`: String<br>`carInfo`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`totalAmount`: Double<br>`paymentAttemptId`: Integer<br>`paymentId`: String<br>`paymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: إنشاء الطلب؛ كوبون؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:94` |

### POST /api/v1/tears/payment/webhook

| البند | القيمة |
|---|---|
| الوظيفة | Webhook من Moyasar (للخادم فقط، يتحقق من secret_token) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | X-Moyasar-Token:String (optional) |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | `String` – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| Response 200 | `String` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعارات؛ WS |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | — |
| المصدر | `PaymentIntentController.java:106` |

### POST /api/v1/tears/payment/mobile/final/confirm

| البند | القيمة |
|---|---|
| الوظيفة | تأكيد دفعة القطع بعد نجاحها في Moyasar SDK |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ConfirmMobilePaymentRequest`](DTO_AND_ENUM_REFERENCE.md#confirmmobilepaymentrequest) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `paymentAttemptId`: Integer<br>`paymentId`: String<br> |
| Response 200 | [`ConfirmFinalMobilePaymentResponse`](DTO_AND_ENUM_REFERENCE.md#confirmfinalmobilepaymentresponse) |
| حقول الرد | `requestId`: Integer<br>`paymentIntentId`: Integer<br>`paymentId`: String<br>`paymentStatus`: String<br>`requestStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار PAYMENT_SUCCEEDED؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:116` |

### POST /api/v1/tears/payment/mobile/final/prepare/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | تحضير دفعة القطع لـ Moyasar SDK (كوبون اختياري؛ 100% = PAID مباشرة) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | couponCode:String (optional) |
| Request Body | — |
| Response 200 | [`FinalMobilePaymentResponse`](DTO_AND_ENUM_REFERENCE.md#finalmobilepaymentresponse) |
| حقول الرد | `paymentAttemptId`: Integer<br>`givenId`: String<br>`amount`: Integer<br>`currency`: String<br>`status`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: محاولة دفع |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PaymentIntentController.java:130` |

### GET /api/v1/tears/payment/success

| البند | القيمة |
|---|---|
| الوظيفة | صفحة نصية بعد نجاح الدفع في المتصفح (لا تعني نجاح الدفع) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `String` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | — |
| المصدر | `PaymentIntentController.java:150` |

### GET /api/v1/tears/payment/cancel

| البند | القيمة |
|---|---|
| الوظيفة | صفحة نصية بعد الإلغاء في المتصفح |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `String` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | لا شيء |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | — |
| المصدر | `PaymentIntentController.java:155` |

## المحفظة Wallet

المصدر: `src/main/java/org/example/tears/Controller/WalletController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/wallet/me` | رصيد المحفظة | CUSTOMER | ✅ |
| 2 | GET | `/api/v1/tears/wallet/transactions` | سجل معاملات المحفظة | CUSTOMER | ✅ |
| 3 | POST | `/api/v1/tears/wallet/deposit/test` | إيداع تجريبي بلا دفع في محفظة المستدعي (ADMIN فقط) | ADMIN | 🔧 |
| 4 | POST | `/api/v1/tears/wallet/topup/mobile/prepare` | تحضير شحن المحفظة لـ Moyasar SDK (amount بالهللة ≥ 100) | CUSTOMER | ✅ |
| 5 | POST | `/api/v1/tears/wallet/topup/mobile/confirm` | تأكيد الشحن بعد نجاحه في Moyasar | CUSTOMER | ✅ |
| 6 | POST | `/api/v1/tears/wallet/initial` | إنشاء الطلب ودفع الدفعة الأولى من المحفظة (مسار مكافئ لـ payment/wallet/pay-request) | CUSTOMER | ✅ |
| 7 | POST | `/api/v1/tears/wallet/final/{requestId}` | دفع القطع المعتمدة من المحفظة مع كوبون اختياري | CUSTOMER | ✅ |

### GET /api/v1/tears/wallet/me

| البند | القيمة |
|---|---|
| الوظيفة | رصيد المحفظة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`WalletResponseDto`](DTO_AND_ENUM_REFERENCE.md#walletresponsedto) |
| حقول الرد | `walletId`: Integer<br>`balance`: Integer<br>`balanceSar`: Double<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `WalletController.java:28` |

### GET /api/v1/tears/wallet/transactions

| البند | القيمة |
|---|---|
| الوظيفة | سجل معاملات المحفظة |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`WalletTransactionResponseDto`](DTO_AND_ENUM_REFERENCE.md#wallettransactionresponsedto)> |
| حقول الرد | `id`: Integer<br>`amount`: Integer<br>`amountSar`: Double<br>`type`: String<br>`paymentMethod`: String<br>`referenceNumber`: String<br>`description`: String<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `WalletController.java:43` |

### POST /api/v1/tears/wallet/deposit/test

| البند | القيمة |
|---|---|
| الوظيفة | إيداع تجريبي بلا دفع في محفظة المستدعي (ADMIN فقط) |
| الوصول الفعلي | ADMIN |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | amount:Integer |
| Request Body | — |
| Response 200 | [`WalletResponseDto`](DTO_AND_ENUM_REFERENCE.md#walletresponsedto) |
| حقول الرد | `walletId`: Integer<br>`balance`: Integer<br>`balanceSar`: Double<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `WalletController.java:67` |

### POST /api/v1/tears/wallet/topup/mobile/prepare

| البند | القيمة |
|---|---|
| الوظيفة | تحضير شحن المحفظة لـ Moyasar SDK (amount بالهللة ≥ 100) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`WalletTopupRequest`](DTO_AND_ENUM_REFERENCE.md#wallettopuprequest) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `amount`: Integer **مطلوب** @Min(100)<br> |
| Response 200 | [`MobilePaymentResponse`](DTO_AND_ENUM_REFERENCE.md#mobilepaymentresponse) |
| حقول الرد | `orderId`: Integer<br>`paymentAttemptId`: Integer<br>`givenId`: String<br>`amount`: Integer<br>`currency`: String<br>`description`: String<br>`paymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: محاولة WALLET_TOPUP |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `WalletController.java:87` |

### POST /api/v1/tears/wallet/topup/mobile/confirm

| البند | القيمة |
|---|---|
| الوظيفة | تأكيد الشحن بعد نجاحه في Moyasar |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ConfirmMobilePaymentRequest`](DTO_AND_ENUM_REFERENCE.md#confirmmobilepaymentrequest) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `paymentAttemptId`: Integer<br>`paymentId`: String<br> |
| Response 200 | [`WalletResponseDto`](DTO_AND_ENUM_REFERENCE.md#walletresponsedto) |
| حقول الرد | `walletId`: Integer<br>`balance`: Integer<br>`balanceSar`: Double<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: إيداع مرة واحدة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `WalletController.java:102` |

### POST /api/v1/tears/wallet/initial

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء الطلب ودفع الدفعة الأولى من المحفظة (مسار مكافئ لـ payment/wallet/pay-request) |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateRequestStepDto`](DTO_AND_ENUM_REFERENCE.md#createrequeststepdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `carId`: Integer<br>`serviceOption`: String **مطلوب**<br>`hydraulicTruck`: boolean<br>`problemDescription`: String **مطلوب**<br>`locationId`: Integer<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`couponCode`: String<br>`paymentMethod`: String<br> |
| Response 200 | [`RequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#requestresponsedto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`totalPrice`: Double<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`hydraulicTruck`: boolean<br>`paymentMethod`: String<br>`paymentStatus`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`location`: LocationDto<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`couponValid`: Boolean<br>`pricingMessage`: String<br>`amountPaid`: Double<br>`amountPaidHalalah`: Integer<br>`initialPaymentMethod`: String<br>`initialPaymentStatus`: String<br>`remainingAmount`: Double<br>`nextPaymentMethod`: String<br>`nextPaymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `WalletController.java:117` |

### POST /api/v1/tears/wallet/final/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | دفع القطع المعتمدة من المحفظة مع كوبون اختياري |
| الوصول الفعلي | CUSTOMER |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | couponCode:String (optional) |
| Request Body | — |
| Response 200 | [`RequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#requestresponsedto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`totalPrice`: Double<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`hydraulicTruck`: boolean<br>`paymentMethod`: String<br>`paymentStatus`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`location`: LocationDto<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`couponValid`: Boolean<br>`pricingMessage`: String<br>`amountPaid`: Double<br>`amountPaidHalalah`: Integer<br>`initialPaymentMethod`: String<br>`initialPaymentStatus`: String<br>`remainingAmount`: Double<br>`nextPaymentMethod`: String<br>`nextPaymentStatus`: String<br>`payment`: PaymentSummaryDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: معاملة PAYMENT؛ كوبون؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| تعليق في الكود | couponCode اختياري: كوبون دفعة التقرير يُطبَّق قبل الخصم من المحفظة |
| المصدر | `WalletController.java:129` |

## الكوبونات Coupons

المصدر: `src/main/java/org/example/tears/Controller/CouponController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/coupons/new` | إنشاء كوبون؛ يعيد كيان Coupon | ADMIN | ✅ |
| 2 | PATCH | `/api/v1/tears/coupons/update/{id}` | تعديل كوبون (الحقول null لا تتغير) | ADMIN | ✅ |
| 3 | GET | `/api/v1/tears/coupons/all` | كل الكوبونات (كيانات) | ADMIN | ✅ |
| 4 | GET | `/api/v1/tears/coupons/admin/stats` | إحصاءات الكوبونات | ADMIN | ✅ |
| 5 | GET | `/api/v1/tears/coupons/admin/all` | قائمة الكوبونات للإدارة | ADMIN | ✅ |
| 6 | GET | `/api/v1/tears/coupons/admin/search` | بحث الكوبونات | ADMIN | ✅ |
| 7 | PUT | `/api/v1/tears/coupons/disable/{id}` | تعطيل كوبون | ADMIN | ✅ |
| 8 | PUT | `/api/v1/tears/coupons/enable/{id}` | تفعيل كوبون | ADMIN | ✅ |
| 9 | DELETE | `/api/v1/tears/coupons/delete/{id}` | حذف كوبون (يُرفض إن كان له استخدامات) | ADMIN | ✅ |
| 10 | GET | `/api/v1/tears/coupons/admin/customers` | العملاء لاختيارهم في كوبون خاص (اسم وجوال) | ADMIN | ✅ |
| 11 | GET | `/api/v1/tears/coupons/admin/{couponId}/usages` | سجل استخدامات كوبون | ADMIN | ✅ |
| 12 | GET | `/api/v1/tears/coupons/admin/customers/{customerId}/balance` | رصيد كوبونات عميل | ADMIN | ✅ |
| 13 | GET | `/api/v1/tears/coupons/admin/customers/{customerId}/balance/transactions` | حركات رصيد كوبونات عميل | ADMIN | ✅ |
| 14 | GET | `/api/v1/tears/coupons/admin/withdrawals` | طلبات سحب رصيد الكوبونات | ADMIN | ✅ |
| 15 | PUT | `/api/v1/tears/coupons/admin/withdrawals/{withdrawalId}/paid` | اعتماد طلب سحب كمدفوع | ADMIN | ✅ |
| 16 | PUT | `/api/v1/tears/coupons/admin/withdrawals/{withdrawalId}/reject` | رفض طلب سحب (يعيد الرصيد) | ADMIN | ✅ |
| 17 | POST | `/api/v1/tears/coupons/validate` | التحقق من كوبون وحساب السعر للدفعة الأولى | CUSTOMER | ✅ |
| 18 | GET | `/api/v1/tears/coupons/customer/coupons` | الكوبونات المتاحة لي | CUSTOMER | ✅ |
| 19 | GET | `/api/v1/tears/coupons/customer/owned` | الكوبونات التي أملكها (تسويق/أصدقاء وعائلة) | CUSTOMER | ✅ |
| 20 | GET | `/api/v1/tears/coupons/customer/balance` | رصيد عمولات كوبوناتي | CUSTOMER | ✅ |
| 21 | GET | `/api/v1/tears/coupons/customer/balance/transactions` | حركات رصيد كوبوناتي | CUSTOMER | ✅ |
| 22 | POST | `/api/v1/tears/coupons/customer/balance/transfer-to-wallet` | تحويل رصيد كوبون للمحفظة | CUSTOMER | ✅ |
| 23 | POST | `/api/v1/tears/coupons/customer/withdrawals` | طلب سحب رصيد كوبون التسويق إلى IBAN | CUSTOMER | ✅ |
| 24 | GET | `/api/v1/tears/coupons/customer/withdrawals` | طلبات السحب الخاصة بي | CUSTOMER | ✅ |

### POST /api/v1/tears/coupons/new

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء كوبون؛ يعيد كيان Coupon |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateCouponRequest`](DTO_AND_ENUM_REFERENCE.md#createcouponrequest) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `code`: String<br>`title`: String<br>`description`: String<br>`discountPercentage`: Integer<br>`fixedDiscount`: Integer<br>`usageLimit`: Integer<br>`minimumOrderPrice`: Integer<br>`maxDiscountAmount`: Integer<br>`expiryDate`: LocalDate<br>`activationDate`: LocalDateTime<br>`oneTimePerUser`: Boolean<br>`eligibleCustomerIds`: List<Integer><br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK)<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`ownerCustomerId`: Integer<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double<br> |
| Response 200 | [`Coupon`](DTO_AND_ENUM_REFERENCE.md#coupon) |
| حقول الرد | `id`: Integer<br>`code`: String **مطلوب**<br>`discountPercentage`: Integer @Min(1) @Max(100)<br>`fixedDiscount`: Integer @Min(1)<br>`title`: String<br>`description`: String<br>`minimumOrderPrice`: Integer @Min(0)<br>`maxDiscountAmount`: Integer @Min(0)<br>`active`: boolean<br>`autoActivationPending`: boolean<br>`expiryDate`: LocalDate **مطلوب**<br>`usageLimit`: Integer **مطلوب** @Min(1)<br>`usedCount`: Integer @Min(0)<br>`oneTimePerUser`: boolean<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) **مطلوب**<br>`eligibleCustomers`: Set<Customer><br>`createdAt`: LocalDateTime<br>`updatedAt`: LocalDateTime<br>`activationDate`: LocalDateTime<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double @Min(0)<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار COUPON_AVAILABLE للعملاء المستهدفين إن كان فعّالًا |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | الإدارة (ADMIN) |
| المصدر | `CouponController.java:54` |

### PATCH /api/v1/tears/coupons/update/{id}

| البند | القيمة |
|---|---|
| الوظيفة | تعديل كوبون (الحقول null لا تتغير) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`UpdateCouponRequest`](DTO_AND_ENUM_REFERENCE.md#updatecouponrequest) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `title`: String<br>`description`: String<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK)<br>`code`: String<br>`discountPercentage`: Integer<br>`fixedDiscount`: Integer<br>`maxDiscountAmount`: Integer<br>`minimumOrderPrice`: Integer<br>`usageLimit`: Integer<br>`customerType`: CouponCustomerType (ALL_CUSTOMERS, NEW_CUSTOMERS, EXISTING_CUSTOMERS)<br>`expiryDate`: LocalDate<br>`updatedAt`: LocalDateTime<br>`activationDate`: LocalDateTime<br>`eligibleCustomerIds`: List<Integer><br>`oneTimePerUser`: Boolean<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`ownerCustomerId`: Integer<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double<br> |
| Response 200 | [`Coupon`](DTO_AND_ENUM_REFERENCE.md#coupon) |
| حقول الرد | `id`: Integer<br>`code`: String **مطلوب**<br>`discountPercentage`: Integer @Min(1) @Max(100)<br>`fixedDiscount`: Integer @Min(1)<br>`title`: String<br>`description`: String<br>`minimumOrderPrice`: Integer @Min(0)<br>`maxDiscountAmount`: Integer @Min(0)<br>`active`: boolean<br>`autoActivationPending`: boolean<br>`expiryDate`: LocalDate **مطلوب**<br>`usageLimit`: Integer **مطلوب** @Min(1)<br>`usedCount`: Integer @Min(0)<br>`oneTimePerUser`: boolean<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) **مطلوب**<br>`eligibleCustomers`: Set<Customer><br>`createdAt`: LocalDateTime<br>`updatedAt`: LocalDateTime<br>`activationDate`: LocalDateTime<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double @Min(0)<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:60` |

### GET /api/v1/tears/coupons/all

| البند | القيمة |
|---|---|
| الوظيفة | كل الكوبونات (كيانات) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`Coupon`](DTO_AND_ENUM_REFERENCE.md#coupon)> |
| حقول الرد | `id`: Integer<br>`code`: String **مطلوب**<br>`discountPercentage`: Integer @Min(1) @Max(100)<br>`fixedDiscount`: Integer @Min(1)<br>`title`: String<br>`description`: String<br>`minimumOrderPrice`: Integer @Min(0)<br>`maxDiscountAmount`: Integer @Min(0)<br>`active`: boolean<br>`autoActivationPending`: boolean<br>`expiryDate`: LocalDate **مطلوب**<br>`usageLimit`: Integer **مطلوب** @Min(1)<br>`usedCount`: Integer @Min(0)<br>`oneTimePerUser`: boolean<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) **مطلوب**<br>`eligibleCustomers`: Set<Customer><br>`createdAt`: LocalDateTime<br>`updatedAt`: LocalDateTime<br>`activationDate`: LocalDateTime<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double @Min(0)<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:69` |

### GET /api/v1/tears/coupons/admin/stats

| البند | القيمة |
|---|---|
| الوظيفة | إحصاءات الكوبونات |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:75` |

### GET /api/v1/tears/coupons/admin/all

| البند | القيمة |
|---|---|
| الوظيفة | قائمة الكوبونات للإدارة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:86` |

### GET /api/v1/tears/coupons/admin/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث الكوبونات |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | search:String (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:97` |

### PUT /api/v1/tears/coupons/disable/{id}

| البند | القيمة |
|---|---|
| الوظيفة | تعطيل كوبون |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`Coupon`](DTO_AND_ENUM_REFERENCE.md#coupon) |
| حقول الرد | `id`: Integer<br>`code`: String **مطلوب**<br>`discountPercentage`: Integer @Min(1) @Max(100)<br>`fixedDiscount`: Integer @Min(1)<br>`title`: String<br>`description`: String<br>`minimumOrderPrice`: Integer @Min(0)<br>`maxDiscountAmount`: Integer @Min(0)<br>`active`: boolean<br>`autoActivationPending`: boolean<br>`expiryDate`: LocalDate **مطلوب**<br>`usageLimit`: Integer **مطلوب** @Min(1)<br>`usedCount`: Integer @Min(0)<br>`oneTimePerUser`: boolean<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) **مطلوب**<br>`eligibleCustomers`: Set<Customer><br>`createdAt`: LocalDateTime<br>`updatedAt`: LocalDateTime<br>`activationDate`: LocalDateTime<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double @Min(0)<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:111` |

### PUT /api/v1/tears/coupons/enable/{id}

| البند | القيمة |
|---|---|
| الوظيفة | تفعيل كوبون |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`Coupon`](DTO_AND_ENUM_REFERENCE.md#coupon) |
| حقول الرد | `id`: Integer<br>`code`: String **مطلوب**<br>`discountPercentage`: Integer @Min(1) @Max(100)<br>`fixedDiscount`: Integer @Min(1)<br>`title`: String<br>`description`: String<br>`minimumOrderPrice`: Integer @Min(0)<br>`maxDiscountAmount`: Integer @Min(0)<br>`active`: boolean<br>`autoActivationPending`: boolean<br>`expiryDate`: LocalDate **مطلوب**<br>`usageLimit`: Integer **مطلوب** @Min(1)<br>`usedCount`: Integer @Min(0)<br>`oneTimePerUser`: boolean<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) **مطلوب**<br>`eligibleCustomers`: Set<Customer><br>`createdAt`: LocalDateTime<br>`updatedAt`: LocalDateTime<br>`activationDate`: LocalDateTime<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`rewardType`: CouponRewardType (FIXED, PERCENTAGE)<br>`rewardValue`: Double @Min(0)<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:117` |

### DELETE /api/v1/tears/coupons/delete/{id}

| البند | القيمة |
|---|---|
| الوظيفة | حذف كوبون (يُرفض إن كان له استخدامات) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:123` |

### GET /api/v1/tears/coupons/admin/customers

| البند | القيمة |
|---|---|
| الوظيفة | العملاء لاختيارهم في كوبون خاص (اسم وجوال) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`AdminCouponCustomerDto`](DTO_AND_ENUM_REFERENCE.md#admincouponcustomerdto)> |
| حقول الرد | `customerId`: Integer<br>`fullName`: String<br>`phoneNumber`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:130` |

### GET /api/v1/tears/coupons/admin/{couponId}/usages

| البند | القيمة |
|---|---|
| الوظيفة | سجل استخدامات كوبون |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | couponId:Integer |
| Query Parameters | page:int (optional default=0), size:int (optional default=20) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | استخدامات كوبون مرتبطة بأرقام الطلبات (KAN-137) |
| المصدر | `CouponController.java:141` |

### GET /api/v1/tears/coupons/admin/customers/{customerId}/balance

| البند | القيمة |
|---|---|
| الوظيفة | رصيد كوبونات عميل |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | customerId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| تعليق في الكود | رصيد عميل وحركاته (KAN-138) |
| المصدر | `CouponController.java:153` |

### GET /api/v1/tears/coupons/admin/customers/{customerId}/balance/transactions

| البند | القيمة |
|---|---|
| الوظيفة | حركات رصيد كوبونات عميل |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | customerId:Integer |
| Query Parameters | page:int (optional default=0), size:int (optional default=20) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:160` |

### GET /api/v1/tears/coupons/admin/withdrawals

| البند | القيمة |
|---|---|
| الوظيفة | طلبات سحب رصيد الكوبونات |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | status:CouponWithdrawalStatus (optional), page:int (optional default=0), size:int (optional default=20) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| تعليق في الكود | طلبات السحب (KAN-134) |
| المصدر | `CouponController.java:172` |

### PUT /api/v1/tears/coupons/admin/withdrawals/{withdrawalId}/paid

| البند | القيمة |
|---|---|
| الوظيفة | اعتماد طلب سحب كمدفوع |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | withdrawalId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`CouponWithdrawalDecisionRequest`](DTO_AND_ENUM_REFERENCE.md#couponwithdrawaldecisionrequest) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `payoutReference`: String @Size(max = 100)<br>`note`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:183` |

### PUT /api/v1/tears/coupons/admin/withdrawals/{withdrawalId}/reject

| البند | القيمة |
|---|---|
| الوظيفة | رفض طلب سحب (يعيد الرصيد) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | withdrawalId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`CouponWithdrawalDecisionRequest`](DTO_AND_ENUM_REFERENCE.md#couponwithdrawaldecisionrequest) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `payoutReference`: String @Size(max = 100)<br>`note`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:194` |

### POST /api/v1/tears/coupons/validate

| البند | القيمة |
|---|---|
| الوظيفة | التحقق من كوبون وحساب السعر للدفعة الأولى |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ValidateCouponDto`](DTO_AND_ENUM_REFERENCE.md#validatecoupondto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `couponCode`: String<br>`totalPrice`: Double<br>`serviceOption`: String<br>`hydraulicTruck`: Boolean<br> |
| Response 200 | [`PricingResponse`](DTO_AND_ENUM_REFERENCE.md#pricingresponse) |
| حقول الرد | `couponValid`: boolean<br>`message`: String<br>`originalPrice`: double<br>`discount`: double<br>`vatAmount`: double<br>`finalPrice`: double<br>`messageKey`: String<br>`messageAr`: String<br>`messageEn`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | العميل (CUSTOMER) — دائمًا على المستخدم الحالي فقط |
| المصدر | `CouponController.java:209` |

### GET /api/v1/tears/coupons/customer/coupons

| البند | القيمة |
|---|---|
| الوظيفة | الكوبونات المتاحة لي |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`CustomerCouponDto`](DTO_AND_ENUM_REFERENCE.md#customercoupondto)> |
| حقول الرد | `id`: Integer<br>`code`: String<br>`title`: String<br>`description`: String<br>`discountPercentage`: Integer<br>`fixedDiscount`: Integer<br>`maxDiscountAmount`: Integer<br>`expiryDate`: LocalDate<br>`serviceOption`: ServiceOption (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK)<br>`couponType`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`applicableStage`: CouponStage (SERVICE, REPORT, BOTH)<br>`minimumOrderPrice`: Integer<br>`oneTimePerUser`: boolean<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:227` |

### GET /api/v1/tears/coupons/customer/owned

| البند | القيمة |
|---|---|
| الوظيفة | الكوبونات التي أملكها (تسويق/أصدقاء وعائلة) |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | الكوبونات التي أملكها (تسويق / أصدقاء وعائلة) وما كسبته منها |
| المصدر | `CouponController.java:238` |

### GET /api/v1/tears/coupons/customer/balance

| البند | القيمة |
|---|---|
| الوظيفة | رصيد عمولات كوبوناتي |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:245` |

### GET /api/v1/tears/coupons/customer/balance/transactions

| البند | القيمة |
|---|---|
| الوظيفة | حركات رصيد كوبوناتي |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | page:int (optional default=0), size:int (optional default=20) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `CouponController.java:252` |

### POST /api/v1/tears/coupons/customer/balance/transfer-to-wallet

| البند | القيمة |
|---|---|
| الوظيفة | تحويل رصيد كوبون للمحفظة |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CouponBalanceTransferRequest`](DTO_AND_ENUM_REFERENCE.md#couponbalancetransferrequest) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `balanceKind`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) **مطلوب**<br>`amount`: Integer **مطلوب** @Min(1)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: حركة رصيد + إيداع محفظة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | استخدام الرصيد داخل التطبيق: تحويله للمحفظة (التسويق والأصدقاء والعائلة) |
| المصدر | `CouponController.java:264` |

### POST /api/v1/tears/coupons/customer/withdrawals

| البند | القيمة |
|---|---|
| الوظيفة | طلب سحب رصيد كوبون التسويق إلى IBAN |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CouponWithdrawalCreateRequest`](DTO_AND_ENUM_REFERENCE.md#couponwithdrawalcreaterequest) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `amount`: Integer **مطلوب** @Min(100)<br>`iban`: String **مطلوب** @Pattern(regexp = "^SA[0-9]{22}$", message = "رقم الآيبان غير صحيح (SA متبوعًا بـ 22 رقمًا)<br>`balanceKind`: CouponType (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL)<br>`note`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| تعليق في الكود | طلب سحب: رصيد التسويق فقط |
| المصدر | `CouponController.java:276` |

### GET /api/v1/tears/coupons/customer/withdrawals

| البند | القيمة |
|---|---|
| الوظيفة | طلبات السحب الخاصة بي |
| الوصول الفعلي | CUSTOMER – `@PreAuthorize(hasRole('CUSTOMER'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | page:int (optional default=0), size:int (optional default=20) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `CouponController.java:287` |

## الإشعارات Notifications

المصدر: `src/main/java/org/example/tears/Controller/NotificationController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/notifications/my-notification` | إشعاراتي (الكل، أو صفحة مع page/size، أو غير المقروء) | أي مستخدم مسجّل | ✅ |
| 2 | GET | `/api/v1/tears/notifications/unread-count` | عدد غير المقروء (في data) | أي مستخدم مسجّل | ✅ |
| 3 | PUT | `/api/v1/tears/notifications/notification/{id}/read` | تعليم إشعار مقروءًا | أي مستخدم مسجّل | ✅ |
| 4 | PUT | `/api/v1/tears/notifications/read-all` | تعليم الكل مقروءًا | أي مستخدم مسجّل | ✅ |
| 5 | POST | `/api/v1/tears/notifications/device` | تسجيل جهاز FCM | أي مستخدم مسجّل | ✅ |
| 6 | DELETE | `/api/v1/tears/notifications/notifications/device` | إلغاء تسجيل جهاز FCM (جسم JSON مع DELETE) | أي مستخدم مسجّل | ✅ |
| 7 | GET | `/api/v1/tears/notifications/admin/devices` | كل الأجهزة المسجلة (فحص الأدمن داخل الكود؛ يعيد 400 لغير الأدمن) | أي مستخدم مسجّل | ⚠️ |
| 8 | GET | `/api/v1/tears/notifications/notification/{id}/request-summary` | ملخص الطلب المرتبط بإشعار | أي مستخدم مسجّل | ✅ |

### GET /api/v1/tears/notifications/my-notification

| البند | القيمة |
|---|---|
| الوظيفة | إشعاراتي (الكل، أو صفحة مع page/size، أو غير المقروء) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | Accept-Language:String (optional) |
| Path Variables | — |
| Query Parameters | page:Integer (optional), size:Integer (optional), unreadOnly:boolean (optional default=false), lang:String (optional) |
| Request Body | — |
| Response 200 | [`NotificationListResponse`](DTO_AND_ENUM_REFERENCE.md#notificationlistresponse) |
| حقول الرد | `items`: List<NotificationDto><br>`unreadCount`: long<br>`hasMore`: boolean<br>`nextCursor`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إشعاراتي: بدون page/size تعيد الكل كما كانت؛ مع page/size تعيد صفحة (page يبدأ من 0). اللغة: lang=en أو Accept-Language: en، والافتراضي العربية. |
| المصدر | `NotificationController.java:30` |

### GET /api/v1/tears/notifications/unread-count

| البند | القيمة |
|---|---|
| الوظيفة | عدد غير المقروء (في data) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | عدد الإشعارات غير المقروءة (للشارة) |
| المصدر | `NotificationController.java:53` |

### PUT /api/v1/tears/notifications/notification/{id}/read

| البند | القيمة |
|---|---|
| الوظيفة | تعليم إشعار مقروءًا |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | قراءة إشعار |
| المصدر | `NotificationController.java:61` |

### PUT /api/v1/tears/notifications/read-all

| البند | القيمة |
|---|---|
| الوظيفة | تعليم الكل مقروءًا |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `NotificationController.java:75` |

### POST /api/v1/tears/notifications/device

| البند | القيمة |
|---|---|
| الوظيفة | تسجيل جهاز FCM |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`RegisterDeviceDto`](DTO_AND_ENUM_REFERENCE.md#registerdevicedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `fcmToken`: String<br>`deviceType`: String<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `NotificationController.java:88` |

### DELETE /api/v1/tears/notifications/notifications/device

| البند | القيمة |
|---|---|
| الوظيفة | إلغاء تسجيل جهاز FCM (جسم JSON مع DELETE) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`UnregisterDeviceDto`](DTO_AND_ENUM_REFERENCE.md#unregisterdevicedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `fcmToken`: String<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `NotificationController.java:102` |

### GET /api/v1/tears/notifications/admin/devices

| البند | القيمة |
|---|---|
| الوظيفة | كل الأجهزة المسجلة (فحص الأدمن داخل الكود؛ يعيد 400 لغير الأدمن) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `NotificationController.java:124` |

### GET /api/v1/tears/notifications/notification/{id}/request-summary

| البند | القيمة |
|---|---|
| الوظيفة | ملخص الطلب المرتبط بإشعار |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`RequestNotificationSummaryDto`](DTO_AND_ENUM_REFERENCE.md#requestnotificationsummarydto) |
| حقول الرد | `orderNumber`: String<br>`customerName`: String<br>`orderValue`: Double<br>`requestSource`: String<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`assignedTechnicianName`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `NotificationController.java:139` |

## الدردشة REST Chat

المصدر: `src/main/java/org/example/tears/Controller/ChatController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/chat/send` | إرسال رسالة عبر REST (بديل STOMP) | أي مستخدم مسجّل | ✅ |
| 2 | GET | `/api/v1/chat/{roomId}/room` | بيانات غرفة | أي مستخدم مسجّل | ✅ |
| 3 | POST | `/api/v1/chat/upload` | رفع ملف للدردشة (multipart، الحقل file) ويعيد الرابط | أي مستخدم مسجّل | ⚠️ |
| 4 | GET | `/api/v1/chat/{roomId}/messages` | رسائل الغرفة بصفحات | أي مستخدم مسجّل | ✅ |
| 5 | PUT | `/api/v1/chat/{roomId}/read` | تعليم رسائل الغرفة مقروءة | أي مستخدم مسجّل | ✅ |
| 6 | GET | `/api/v1/chat/{roomId}/online` | هل الطرف الآخر متصل | أي مستخدم مسجّل | ✅ |
| 7 | POST | `/api/v1/chat/direct/{employeeId}` | إنشاء/جلب غرفة مباشرة مع موظف | أي مستخدم مسجّل | ⚠️ |
| 8 | GET | `/api/v1/chat/my-rooms` | غرفي | أي مستخدم مسجّل | ✅ |

### POST /api/v1/chat/send

| البند | القيمة |
|---|---|
| الوظيفة | إرسال رسالة عبر REST (بديل STOMP) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`SendMessageDto`](DTO_AND_ENUM_REFERENCE.md#sendmessagedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `roomId`: Integer **مطلوب**<br>`type`: MessageType (TEXT, IMAGE, FILE, VOICE, SYSTEM) **مطلوب**<br>`message`: String<br>`fileUrl`: String<br>`fileName`: String<br>`fileSize`: Long<br>`voiceDuration`: Integer<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS /topic/chat/{roomId}؛ إشعار CHAT_MESSAGE_RECEIVED |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatController.java:27` |

### GET /api/v1/chat/{roomId}/room

| البند | القيمة |
|---|---|
| الوظيفة | بيانات غرفة |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | roomId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatController.java:46` |

### POST /api/v1/chat/upload

| البند | القيمة |
|---|---|
| الوظيفة | رفع ملف للدردشة (multipart، الحقل file) ويعيد الرابط |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Multipart (multipart/form-data) | file:MultipartFile |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف في uploads/chat (عام) |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `ChatController.java:70` |

### GET /api/v1/chat/{roomId}/messages

| البند | القيمة |
|---|---|
| الوظيفة | رسائل الغرفة بصفحات |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | roomId:Integer |
| Query Parameters | page:Integer (optional), size:Integer (optional default=30) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatController.java:90` |

### PUT /api/v1/chat/{roomId}/read

| البند | القيمة |
|---|---|
| الوظيفة | تعليم رسائل الغرفة مقروءة |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | roomId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS /topic/chat/{roomId}/read |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatController.java:116` |

### GET /api/v1/chat/{roomId}/online

| البند | القيمة |
|---|---|
| الوظيفة | هل الطرف الآخر متصل |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | roomId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatController.java:135` |

### POST /api/v1/chat/direct/{employeeId}

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء/جلب غرفة مباشرة مع موظف |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | employeeId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `ChatController.java:154` |

### GET /api/v1/chat/my-rooms

| البند | القيمة |
|---|---|
| الوظيفة | غرفي |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatController.java:179` |

## الدردشة STOMP Chat WebSocket

المصدر: `src/main/java/org/example/tears/Controller/ChatSocketController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | STOMP | `/app/chat.send` | STOMP: إرسال رسالة (SEND إلى /app/chat.send) | اتصال STOMP بتوكن ACCESS صالح؛ أطراف الغرفة والأدمن فقط | ✅ |
| 2 | STOMP | `/app/chat.typing` | STOMP: مؤشر الكتابة (SEND إلى /app/chat.typing) | اتصال STOMP بتوكن ACCESS صالح؛ أطراف الغرفة والأدمن فقط | ✅ |
| 3 | STOMP | `/app/chat.delete` | STOMP: حذف رسالة (SEND إلى /app/chat.delete) | اتصال STOMP بتوكن ACCESS صالح؛ أطراف الغرفة والأدمن فقط | ✅ |

### STOMP SEND /app/chat.send

| البند | القيمة |
|---|---|
| الوظيفة | STOMP: إرسال رسالة (SEND إلى /app/chat.send) |
| الوصول الفعلي | اتصال STOMP بتوكن ACCESS صالح؛ أطراف الغرفة والأدمن فقط |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | STOMP CONNECT: `Authorization: Bearer <accessToken>` |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`SendMessageDto`](DTO_AND_ENUM_REFERENCE.md#sendmessagedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `roomId`: Integer **مطلوب**<br>`type`: MessageType (TEXT, IMAGE, FILE, VOICE, SYSTEM) **مطلوب**<br>`message`: String<br>`fileUrl`: String<br>`fileName`: String<br>`fileSize`: Long<br>`voiceDuration`: Integer<br> |
| Response 200 | لا رد مباشر؛ النتيجة تُبث على قناة الغرفة، والأخطاء على `/user/queue/errors` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS /topic/chat/{roomId}؛ إشعار |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatSocketController.java:38` |

### STOMP SEND /app/chat.typing

| البند | القيمة |
|---|---|
| الوظيفة | STOMP: مؤشر الكتابة (SEND إلى /app/chat.typing) |
| الوصول الفعلي | اتصال STOMP بتوكن ACCESS صالح؛ أطراف الغرفة والأدمن فقط |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | STOMP CONNECT: `Authorization: Bearer <accessToken>` |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`TypingDto`](DTO_AND_ENUM_REFERENCE.md#typingdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `roomId`: Integer<br>`typing`: Boolean<br> |
| Response 200 | لا رد مباشر؛ النتيجة تُبث على قناة الغرفة، والأخطاء على `/user/queue/errors` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | WS /topic/chat/{roomId}/typing |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatSocketController.java:47` |

### STOMP SEND /app/chat.delete

| البند | القيمة |
|---|---|
| الوظيفة | STOMP: حذف رسالة (SEND إلى /app/chat.delete) |
| الوصول الفعلي | اتصال STOMP بتوكن ACCESS صالح؛ أطراف الغرفة والأدمن فقط |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | STOMP CONNECT: `Authorization: Bearer <accessToken>` |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`DeleteMessageDto`](DTO_AND_ENUM_REFERENCE.md#deletemessagedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `messageId`: Integer<br> |
| Response 200 | لا رد مباشر؛ النتيجة تُبث على قناة الغرفة، والأخطاء على `/user/queue/errors` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS /topic/chat/{roomId}/delete |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ChatSocketController.java:56` |

## طلبات الموظف (الفني) Employee Requests

المصدر: `src/main/java/org/example/tears/Controller/EmployeeRequestController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/employee/requests/my/requests` | طلباتي كموظف (فلترة بالحالة والنوع) | EMPLOYEE | ✅ |
| 2 | GET | `/api/v1/tears/employee/requests/details/{id}` | تفاصيل طلب للموظف | EMPLOYEE | ✅ |
| 3 | GET | `/api/v1/tears/employee/requests/requests/count/all` | عدد كل الطلبات | EMPLOYEE | ✅ |
| 4 | GET | `/api/v1/tears/employee/requests/my/requests/count` | عدد طلباتي | EMPLOYEE | ✅ |
| 5 | GET | `/api/v1/tears/employee/requests/requests/search` | بحث كل الطلبات برقم الطلب أو اللوحة | EMPLOYEE | ✅ |
| 6 | GET | `/api/v1/tears/employee/requests/my/search` | بحث في طلباتي | EMPLOYEE | ✅ |
| 7 | PUT | `/api/v1/tears/employee/requests/{id}/status` | تغيير حالة الطلب (الفني المسند فقط، وفق جدول الانتقالات) | EMPLOYEE | ✅ |
| 8 | POST | `/api/v1/tears/employee/requests/{id}/receive` | استلام السيارة: رفع صور (≥5 تنقل إلى RECEIVED) مع ملاحظة | EMPLOYEE | ✅ |
| 9 | POST | `/api/v1/tears/employee/requests/{id}/receive/images` | رفع صور استلام إضافية | EMPLOYEE | ✅ |
| 10 | DELETE | `/api/v1/tears/employee/requests/{id}/receive/images/{imageId}` | حذف صورة استلام قبل الاكتمال | EMPLOYEE | ✅ |
| 11 | POST | `/api/v1/tears/employee/requests/{id}/receive/complete` | إكمال الاستلام (يتطلب 5 صور محفوظة) | EMPLOYEE | ✅ |
| 12 | GET | `/api/v1/tears/employee/requests/{id}/timeline` | الخط الزمني للموظف | EMPLOYEE | ✅ |
| 13 | POST | `/api/v1/tears/employee/requests/{id}/add-parts` | تسجيل قطع (ينقل INSPECTION_IN_PROGRESS إلى PARTS_REGISTERING) | EMPLOYEE | ✅ |
| 14 | GET | `/api/v1/tears/employee/requests/{id}/pricing-employees` | موظفو التسعير المتاحون | EMPLOYEE | ✅ |
| 15 | POST | `/api/v1/tears/employee/requests/{id}/assign-pricing-employee` | اختيار موظف تسعير للطلب | EMPLOYEE | ✅ |
| 16 | PUT | `/api/v1/tears/employee/requests/{id}/parts/{partId}` | تعديل قطعة | EMPLOYEE | ✅ |
| 17 | DELETE | `/api/v1/tears/employee/requests/{id}/parts/{partId}` | حذف قطعة | EMPLOYEE | ✅ |
| 18 | PUT | `/api/v1/tears/employee/requests/{id}/pricing-employee` | تغيير موظف التسعير المختار | EMPLOYEE | ✅ |
| 19 | GET | `/api/v1/tears/employee/requests/{id}/pricing-summary` | ملخص التسعير | EMPLOYEE | ✅ |
| 20 | POST | `/api/v1/tears/employee/requests/{id}/send-to-pricing` | إرسال القطع للتسعير (PARTS_REGISTERING إلى PRICING) | EMPLOYEE | ✅ |
| 21 | GET | `/api/v1/tears/employee/requests/{id}/get-parts` | قطع الطلب | EMPLOYEE | ✅ |
| 22 | GET | `/api/v1/tears/employee/requests/{requestId}/report` | معاينة التقرير الحالي | EMPLOYEE | ✅ |
| 23 | GET | `/api/v1/tears/employee/requests/reports/{reportId}/preview` | معاينة إصدار تقرير | EMPLOYEE | ✅ |
| 24 | GET | `/api/v1/tears/employee/requests/reports/{reportId}/download` | تنزيل إصدار تقرير PDF | EMPLOYEE | ✅ |
| 25 | POST | `/api/v1/tears/employee/requests/{id}/reports` | إنشاء تقرير الإصلاح من القطع المسعّرة | EMPLOYEE | ✅ |
| 26 | POST | `/api/v1/tears/employee/requests/{id}/reports/send` | إرسال تقرير الإصلاح للعميل (العميل: WAITING_APPROVAL) | EMPLOYEE | ✅ |
| 27 | POST | `/api/v1/tears/employee/requests/{id}/purchase/send` | إرسال القطع المعتمدة المدفوعة للشراء (REPORT_WRITING إلى PURCHASING) | EMPLOYEE | ✅ |
| 28 | GET | `/api/v1/tears/employee/requests/{id}/purchase` | مهمة الشراء | EMPLOYEE | ✅ |
| 29 | POST | `/api/v1/tears/employee/requests/{id}/repair-invoices` | رفع فاتورة الإصلاح (multipart: file + note) | EMPLOYEE | ✅ |
| 30 | GET | `/api/v1/tears/employee/requests/{id}/cycles` | دورات الطلب | EMPLOYEE | ✅ |
| 31 | GET | `/api/v1/tears/employee/requests/{id}/reports/history` | سجل تقارير الإصلاح | EMPLOYEE | ✅ |
| 32 | GET | `/api/v1/tears/employee/requests/{id}/parts/payment-status` | حالة دفع كل قطعة | EMPLOYEE | ✅ |
| 33 | GET | `/api/v1/tears/employee/requests/{id}/pricing-cycles` | دورات التسعير | EMPLOYEE | ✅ |
| 34 | GET | `/api/v1/tears/employee/requests/{id}/parts/history` | سجل تغييرات القطع | EMPLOYEE | ✅ |
| 35 | PUT | `/api/v1/tears/employee/requests/{requestId}/send-to-customer` | إرسال التقرير للعميل (نسخة أخرى) | EMPLOYEE | ⚠️ |
| 36 | PATCH | `/api/v1/tears/employee/requests/warranty/{warrantyId}/status` | تغيير حالة طلب ضمان (status كـ query) | EMPLOYEE | ✅ |
| 37 | POST | `/api/v1/tears/employee/requests/warranty/{warrantyId}/receive` | استلام سيارة الضمان مع صور | EMPLOYEE | ✅ |
| 38 | GET | `/api/v1/tears/employee/requests/warranty/{warrantyId}/timeline` | الخط الزمني للضمان | EMPLOYEE | ✅ |
| 39 | GET | `/api/v1/tears/employee/requests/warranty/{warrantyId}/details` | تفاصيل الضمان للموظف | EMPLOYEE | ✅ |

### GET /api/v1/tears/employee/requests/my/requests

| البند | القيمة |
|---|---|
| الوظيفة | طلباتي كموظف (فلترة بالحالة والنوع) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | status:StaffRequestStatus (optional), type:String (optional default=ALL) |
| Request Body | — |
| Response 200 | List<[`EmployeeRequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#employeerequestresponsedto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`requestState`: String<br>`serviceOption`: String<br>`problemDescription`: String<br>`status`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`address`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`notes`: List<RequestNoteDTO><br>`warrantyEligible`: Boolean<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`warrantyRequestId`: Integer<br>`requestType`: String<br>`warrantyDescription`: String<br>`employeeImagesReceived`: boolean<br>`employeeReportReceived`: boolean<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:40` |

### GET /api/v1/tears/employee/requests/details/{id}

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل طلب للموظف |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`EmployeeRequestDetailsDto`](DTO_AND_ENUM_REFERENCE.md#employeerequestdetailsdto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`serviceOption`: String<br>`customerName`: String<br>`customerPhone`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`address`: String<br>`locationTitle`: String<br>`locationLatitude`: Double<br>`locationLongitude`: Double<br>`googleMapsUrl`: String<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`city`: String<br>`images`: List<RequestImageDto><br>`timeline`: List<TimelineItemDto><br>`notes`: List<RequestNoteDTO><br>`reports`: List<EmployeeReportCardDto><br>`activityTimeline`: List<EmployeeRequestActivityDto><br>`receivingImagesCount`: int<br>`minimumReceivingImages`: int<br>`canCompleteReceiving`: boolean<br>`canUploadReceivingImages`: boolean<br>`canStartInspection`: boolean<br>`problemDescription`: String<br>`createdAt`: LocalDateTime<br>`customerSelectedDelivery`: Boolean<br>`deliveryDate`: LocalDate<br>`deliveryTime`: LocalTime<br>`deliveryDay`: String<br>`deliveryLocation`: String<br>`customerApproved`: Boolean<br>`initialPaid`: boolean<br>`finalPaid`: boolean<br>`paymentStatus`: PaymentStatus (PENDING, INITIATED, PAID, EXPIRED, FAILED, REFUNDED)<br>`paymentMethod`: PaymentMethod (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON)<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`initialPaymentAmount`: Double<br>`finalPrice`: Integer<br>`remainingAmount`: Double<br>`couponValid`: Boolean<br>`pricingEmployeeName`: String<br>`pricingEmployeePhone`: String<br>`partsRegistered`: boolean<br>`partsCount`: int<br>`imagesCount`: int<br>`pricingEmployeeSelected`: boolean<br>`canSendToPricing`: boolean<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: WarrantyStatus (REQUEST_SENT, PENDING_REVIEW, APPROVED, REJECTED, RECEIVED, INSPECTION, REPAIRING, TESTING, DELIVERY_IN_PROGRESS, DELIVERED)<br>`warrantyDescription`: String<br>`warrantyImages`: List<WarrantyImageResponseDto><br>`warrantyTimeline`: List< EmployeeWarrantyStatusHistoryDto><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:53` |

### GET /api/v1/tears/employee/requests/requests/count/all

| البند | القيمة |
|---|---|
| الوظيفة | عدد كل الطلبات |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Long` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:66` |

### GET /api/v1/tears/employee/requests/my/requests/count

| البند | القيمة |
|---|---|
| الوظيفة | عدد طلباتي |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `long` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:71` |

### GET /api/v1/tears/employee/requests/requests/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث كل الطلبات برقم الطلب أو اللوحة |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | orderNumber:String (optional), plateArabic:String (optional), plateEnglish:String (optional) |
| Request Body | — |
| Response 200 | List<[`RequestSummaryDto`](DTO_AND_ENUM_REFERENCE.md#requestsummarydto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`stage`: String<br>`customerName`: String<br>`customerPhone`: String<br>`assignedTechnician`: String<br>`serviceName`: String<br>`city`: String<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:77` |

### GET /api/v1/tears/employee/requests/my/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث في طلباتي |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | orderNumber:String (optional), plateArabic:String (optional), plateEnglish:String (optional) |
| Request Body | — |
| Response 200 | List<[`EmployeeRequestResponseDto`](DTO_AND_ENUM_REFERENCE.md#employeerequestresponsedto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`requestState`: String<br>`serviceOption`: String<br>`problemDescription`: String<br>`status`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`address`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`notes`: List<RequestNoteDTO><br>`warrantyEligible`: Boolean<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: String<br>`warrantyRequestId`: Integer<br>`requestType`: String<br>`warrantyDescription`: String<br>`employeeImagesReceived`: boolean<br>`employeeReportReceived`: boolean<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:97` |

### PUT /api/v1/tears/employee/requests/{id}/status

| البند | القيمة |
|---|---|
| الوظيفة | تغيير حالة الطلب (الفني المسند فقط، وفق جدول الانتقالات) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`UpdateStatusDTO`](DTO_AND_ENUM_REFERENCE.md#updatestatusdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `status`: StaffRequestStatus (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED)<br>`note`: String<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل؛ إشعار للعميل؛ WS متعدد |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:115` |

### POST /api/v1/tears/employee/requests/{id}/receive

| البند | القيمة |
|---|---|
| الوظيفة | استلام السيارة: رفع صور (≥5 تنقل إلى RECEIVED) مع ملاحظة |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | note:String (optional) |
| Multipart (multipart/form-data) | images:List<MultipartFile> (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملفات uploads/receipts؛ إشعار REQUEST_IN_PREPARATION عند اكتمال 5 صور؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:131` |

### POST /api/v1/tears/employee/requests/{id}/receive/images

| البند | القيمة |
|---|---|
| الوظيفة | رفع صور استلام إضافية |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Multipart (multipart/form-data) | images:List<MultipartFile> (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملفات |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `EmployeeRequestController.java:160` |

### DELETE /api/v1/tears/employee/requests/{id}/receive/images/{imageId}

| البند | القيمة |
|---|---|
| الوظيفة | حذف صورة استلام قبل الاكتمال |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer, imageId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:176` |

### POST /api/v1/tears/employee/requests/{id}/receive/complete

| البند | القيمة |
|---|---|
| الوظيفة | إكمال الاستلام (يتطلب 5 صور محفوظة) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | note:String (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `EmployeeRequestController.java:189` |

### GET /api/v1/tears/employee/requests/{id}/timeline

| البند | القيمة |
|---|---|
| الوظيفة | الخط الزمني للموظف |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:199` |

### POST /api/v1/tears/employee/requests/{id}/add-parts

| البند | القيمة |
|---|---|
| الوظيفة | تسجيل قطع (ينقل INSPECTION_IN_PROGRESS إلى PARTS_REGISTERING) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AddPartsDto`](DTO_AND_ENUM_REFERENCE.md#addpartsdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `generalNote`: String<br>`parts`: List<PartDto> **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل القطع |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إضافة قطعة |
| المصدر | `EmployeeRequestController.java:212` |

### GET /api/v1/tears/employee/requests/{id}/pricing-employees

| البند | القيمة |
|---|---|
| الوظيفة | موظفو التسعير المتاحون |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | عرض موظفي التسعير المتاحين للطلب |
| المصدر | `EmployeeRequestController.java:225` |

### POST /api/v1/tears/employee/requests/{id}/assign-pricing-employee

| البند | القيمة |
|---|---|
| الوظيفة | اختيار موظف تسعير للطلب |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AssignPricingEmployeeDto`](DTO_AND_ENUM_REFERENCE.md#assignpricingemployeedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `pricingEmployeeId`: Integer<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إسناد الطلب لموظف التسعير المختار |
| المصدر | `EmployeeRequestController.java:247` |

### PUT /api/v1/tears/employee/requests/{id}/parts/{partId}

| البند | القيمة |
|---|---|
| الوظيفة | تعديل قطعة |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer, partId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`PartDto`](DTO_AND_ENUM_REFERENCE.md#partdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `name`: String<br>`type`: String<br>`quantity`: Integer<br>`laborCost`: Integer<br>`notes`: String<br>`finalPrice`: Integer<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | تعديل قطعة مسجلة |
| المصدر | `EmployeeRequestController.java:272` |

### DELETE /api/v1/tears/employee/requests/{id}/parts/{partId}

| البند | القيمة |
|---|---|
| الوظيفة | حذف قطعة |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer, partId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | حذف قطعة مسجلة |
| المصدر | `EmployeeRequestController.java:286` |

### PUT /api/v1/tears/employee/requests/{id}/pricing-employee

| البند | القيمة |
|---|---|
| الوظيفة | تغيير موظف التسعير المختار |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AssignPricingEmployeeDto`](DTO_AND_ENUM_REFERENCE.md#assignpricingemployeedto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `pricingEmployeeId`: Integer<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | اختيار موظف التسعير (يحفظ الاختيار فقط، بدون إرسال ولا إشعار) |
| المصدر | `EmployeeRequestController.java:299` |

### GET /api/v1/tears/employee/requests/{id}/pricing-summary

| البند | القيمة |
|---|---|
| الوظيفة | ملخص التسعير |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | ملخص ما قبل الإرسال: وصف المشكلة + المسعّر المختار + القطع والأجور |
| المصدر | `EmployeeRequestController.java:316` |

### POST /api/v1/tears/employee/requests/{id}/send-to-pricing

| البند | القيمة |
|---|---|
| الوظيفة | إرسال القطع للتسعير (PARTS_REGISTERING إلى PRICING) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ دورة تسعير؛ إشعار لموظف التسعير؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إرسال القطع للمسعّر (بعد نافذة التأكيد) |
| المصدر | `EmployeeRequestController.java:330` |

### GET /api/v1/tears/employee/requests/{id}/get-parts

| البند | القيمة |
|---|---|
| الوظيفة | قطع الطلب |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:351` |

### GET /api/v1/tears/employee/requests/{requestId}/report

| البند | القيمة |
|---|---|
| الوظيفة | معاينة التقرير الحالي |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| تعليق في الكود | معاينة التقرير |
| المصدر | `EmployeeRequestController.java:370` |

### GET /api/v1/tears/employee/requests/reports/{reportId}/preview

| البند | القيمة |
|---|---|
| الوظيفة | معاينة إصدار تقرير |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `EmployeeRequestController.java:388` |

### GET /api/v1/tears/employee/requests/reports/{reportId}/download

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل إصدار تقرير PDF |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:398` |

### POST /api/v1/tears/employee/requests/{id}/reports

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء تقرير الإصلاح من القطع المسعّرة |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | تقارير الإصلاح (موظف الصيانة) إنشاء إصدار تقرير جديد بعد مراجعة القطع والأسعار |
| المصدر | `EmployeeRequestController.java:414` |

### POST /api/v1/tears/employee/requests/{id}/reports/send

| البند | القيمة |
|---|---|
| الوظيفة | إرسال تقرير الإصلاح للعميل (العميل: WAITING_APPROVAL) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار REPORT_ATTACHED؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إرسال آخر إصدار للعميل (نفس send-to-customer) |
| المصدر | `EmployeeRequestController.java:424` |

### POST /api/v1/tears/employee/requests/{id}/purchase/send

| البند | القيمة |
|---|---|
| الوظيفة | إرسال القطع المعتمدة المدفوعة للشراء (REPORT_WRITING إلى PURCHASING) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`PurchaseSendDto`](DTO_AND_ENUM_REFERENCE.md#purchasesenddto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `note`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: مهمة شراء؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | الشراء وفاتورة الإصلاح ودورات الطلب (موظف الصيانة) إرسال القطع المعتمدة والمدفوعة لموظف التسعير للشراء → «جاري شراء القطع» |
| المصدر | `EmployeeRequestController.java:438` |

### GET /api/v1/tears/employee/requests/{id}/purchase

| البند | القيمة |
|---|---|
| الوظيفة | مهمة الشراء |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | مهمة الشراء الحالية (حالتها والقطع؛ تفاصيل الفواتير لمن يحق له فقط) |
| المصدر | `EmployeeRequestController.java:449` |

### POST /api/v1/tears/employee/requests/{id}/repair-invoices

| البند | القيمة |
|---|---|
| الوظيفة | رفع فاتورة الإصلاح (multipart: file + note) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | note:String (optional) |
| Multipart (multipart/form-data) | file:MultipartFile |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملف خاص private-uploads |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إرفاق فاتورة الإصلاح (شرط الانتقال إلى «قيد الاختبار») |
| المصدر | `EmployeeRequestController.java:459` |

### GET /api/v1/tears/employee/requests/{id}/cycles

| البند | القيمة |
|---|---|
| الوظيفة | دورات الطلب |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | تاريخ دورات الطلب: الفحص، التسعير، الشراء، الإصلاح |
| المصدر | `EmployeeRequestController.java:471` |

### GET /api/v1/tears/employee/requests/{id}/reports/history

| البند | القيمة |
|---|---|
| الوظيفة | سجل تقارير الإصلاح |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | كل إصدارات التقارير مع نسخة القطع والمبالغ ودورة التسعير |
| المصدر | `EmployeeRequestController.java:481` |

### GET /api/v1/tears/employee/requests/{id}/parts/payment-status

| البند | القيمة |
|---|---|
| الوظيفة | حالة دفع كل قطعة |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | قطع العمل مع قرار العميل وحالة السداد والجاهزية للإصلاح (المدفوعة مقفلة) |
| المصدر | `EmployeeRequestController.java:491` |

### GET /api/v1/tears/employee/requests/{id}/pricing-cycles

| البند | القيمة |
|---|---|
| الوظيفة | دورات التسعير |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | دورات التسعير |
| المصدر | `EmployeeRequestController.java:501` |

### GET /api/v1/tears/employee/requests/{id}/parts/history

| البند | القيمة |
|---|---|
| الوظيفة | سجل تغييرات القطع |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | سجل تعديلات القطع |
| المصدر | `EmployeeRequestController.java:511` |

### PUT /api/v1/tears/employee/requests/{requestId}/send-to-customer

| البند | القيمة |
|---|---|
| الوظيفة | إرسال التقرير للعميل (نسخة أخرى) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| تعليق في الكود | إرسال التقرير للعميل |
| المصدر | `EmployeeRequestController.java:521` |

### PATCH /api/v1/tears/employee/requests/warranty/{warrantyId}/status

| البند | القيمة |
|---|---|
| الوظيفة | تغيير حالة طلب ضمان (status كـ query) |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | warrantyId:Integer |
| Query Parameters | status:WarrantyStatus |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار WARRANTY_STATUS_UPDATED؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:535` |

### POST /api/v1/tears/employee/requests/warranty/{warrantyId}/receive

| البند | القيمة |
|---|---|
| الوظيفة | استلام سيارة الضمان مع صور |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | warrantyId:Integer |
| Query Parameters | — |
| Multipart (multipart/form-data) | images:List<MultipartFile> |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملفات؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:558` |

### GET /api/v1/tears/employee/requests/warranty/{warrantyId}/timeline

| البند | القيمة |
|---|---|
| الوظيفة | الخط الزمني للضمان |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | warrantyId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:583` |

### GET /api/v1/tears/employee/requests/warranty/{warrantyId}/details

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل الضمان للموظف |
| الوصول الفعلي | EMPLOYEE – `@PreAuthorize(hasRole('EMPLOYEE'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | warrantyId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `EmployeeRequestController.java:595` |

## التسعير والشراء Pricing

المصدر: `src/main/java/org/example/tears/Controller/PricingController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/pricing/requests/{requestId}/purchase` | مهمة الشراء لموظف التسعير | EMPLOYEE | ✅ |
| 2 | POST | `/api/v1/tears/pricing/requests/{requestId}/purchase/invoices` | رفع فاتورة شراء (multipart: file + note) | EMPLOYEE | ✅ |
| 3 | PUT | `/api/v1/tears/pricing/requests/{requestId}/purchase/complete` | إنهاء الشراء (بعد فاتورة شراء) | EMPLOYEE | ✅ |
| 4 | PUT | `/api/v1/tears/pricing/requests/{requestId}/start` | بدء التسعير (pricingStatus=PRICING) | EMPLOYEE | ✅ |
| 5 | GET | `/api/v1/tears/pricing/my/requests` | طلبات التسعير الخاصة بي | EMPLOYEE | ✅ |
| 6 | GET | `/api/v1/tears/pricing/requests/{id}/details` | تفاصيل طلب للتسعير | EMPLOYEE | ✅ |
| 7 | PUT | `/api/v1/tears/pricing/requests/{requestId}/prising` | حفظ أسعار القطع (اسم المسار prising كما في الكود) | EMPLOYEE | ✅ |
| 8 | PUT | `/api/v1/tears/pricing/requests/{requestId}/finish-pricing` | إنهاء التسعير (PRICING إلى REPORT_WRITING) | EMPLOYEE | ✅ |
| 9 | GET | `/api/v1/tears/pricing/requests/{requestId}/approval-report/download` | تنزيل تقرير الموافقة PDF | EMPLOYEE | ✅ |
| 10 | GET | `/api/v1/tears/pricing/requests/{requestId}/download_report` | تنزيل التقرير PDF | EMPLOYEE | ✅ |

### GET /api/v1/tears/pricing/requests/{requestId}/purchase

| البند | القيمة |
|---|---|
| الوظيفة | مهمة الشراء لموظف التسعير |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | مهمة الشراء الحالية: القطع المعتمدة والمدفوعة + فواتير الشراء التي رفعها |
| المصدر | `PricingController.java:36` |

### POST /api/v1/tears/pricing/requests/{requestId}/purchase/invoices

| البند | القيمة |
|---|---|
| الوظيفة | رفع فاتورة شراء (multipart: file + note) |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | note:String (optional) |
| Multipart (multipart/form-data) | file:MultipartFile |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ ملف خاص |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إرفاق فاتورة شراء (للتقرير المعتمد كاملًا؛ يمكن أكثر من فاتورة، ويُمنع تكرار نفس الملف) |
| المصدر | `PricingController.java:46` |

### PUT /api/v1/tears/pricing/requests/{requestId}/purchase/complete

| البند | القيمة |
|---|---|
| الوظيفة | إنهاء الشراء (بعد فاتورة شراء) |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | إنهاء الشراء وإعادة الطلب لموظف الصيانة (يتطلب فاتورة شراء واحدة على الأقل) |
| المصدر | `PricingController.java:58` |

### PUT /api/v1/tears/pricing/requests/{requestId}/start

| البند | القيمة |
|---|---|
| الوظيفة | بدء التسعير (pricingStatus=PRICING) |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PricingController.java:68` |

### GET /api/v1/tears/pricing/my/requests

| البند | القيمة |
|---|---|
| الوظيفة | طلبات التسعير الخاصة بي |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`PricingRequestCardDto`](DTO_AND_ENUM_REFERENCE.md#pricingrequestcarddto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`pricingStatus`: String<br>`serviceOption`: String<br>`address`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`createdAt`: LocalDateTime<br>`reportRejected`: boolean<br>`tags`: List<String><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PricingController.java:83` |

### GET /api/v1/tears/pricing/requests/{id}/details

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل طلب للتسعير |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`PricingRequestDetailsDto`](DTO_AND_ENUM_REFERENCE.md#pricingrequestdetailsdto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`pricingStatus`: String<br>`serviceOption`: String<br>`technicianName`: String<br>`technicianPhone`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`address`: String<br>`createdAt`: LocalDateTime<br>`problemDescription`: String<br>`technicianNote`: String<br>`notes`: List<RequestNoteDTO><br>`reportReady`: Boolean<br>`reportVersion`: Integer<br>`timeline`: List<PricingTimelineDto><br>`reportSent`: Boolean<br>`reportNumber`: String<br>`reportRejected`: boolean<br>`customerDecision`: String<br>`customerDecisionLabel`: String<br>`documents`: List<PricingDocumentDto><br>`tags`: List<String><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PricingController.java:93` |

### PUT /api/v1/tears/pricing/requests/{requestId}/prising

| البند | القيمة |
|---|---|
| الوظيفة | حفظ أسعار القطع (اسم المسار prising كما في الكود) |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`PricingRequestDto`](DTO_AND_ENUM_REFERENCE.md#pricingrequestdto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `parts`: List<PricingPartDto><br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PricingController.java:106` |

### PUT /api/v1/tears/pricing/requests/{requestId}/finish-pricing

| البند | القيمة |
|---|---|
| الوظيفة | إنهاء التسعير (PRICING إلى REPORT_WRITING) |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار للفني؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PricingController.java:121` |

### GET /api/v1/tears/pricing/requests/{requestId}/approval-report/download

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل تقرير الموافقة PDF |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `PricingController.java:141` |

### GET /api/v1/tears/pricing/requests/{requestId}/download_report

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل التقرير PDF |
| الوصول الفعلي | EMPLOYEE |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `PricingController.java:150` |

## التذاكر والدعم ومراجعة الضمان Tickets / Support

المصدر: `src/main/java/org/example/tears/Controller/TicketController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/ticket/creat` | إنشاء تذكرة دعم (فني فقط؛ اسم المسار creat كما في الكود) | أي مستخدم مسجّل | ✅ |
| 2 | GET | `/api/v1/tears/ticket/ticket/{ticketId}/room` | غرفة دردشة التذكرة | أي مستخدم مسجّل | ✅ |
| 3 | GET | `/api/v1/tears/ticket/my` | تذاكري | أي مستخدم مسجّل | ✅ |
| 4 | GET | `/api/v1/tears/ticket/details/{ticketId}` | تفاصيل تذكرة | أي مستخدم مسجّل | ✅ |
| 5 | PUT | `/api/v1/tears/ticket/update/{ticketId}/status` | تغيير حالة تذكرة (الدعم) | أي مستخدم مسجّل | ✅ |
| 6 | GET | `/api/v1/tears/ticket/search` | بحث تذكرة برقم الطلب | أي مستخدم مسجّل | ✅ |
| 7 | GET | `/api/v1/tears/ticket/support/all-ticket` | كل التذاكر لموظف الدعم | أي مستخدم مسجّل | ✅ |
| 8 | PUT | `/api/v1/tears/ticket/warranty/{id}/approve` | قبول طلب ضمان (الدعم) | أي مستخدم مسجّل | ✅ |
| 9 | PUT | `/api/v1/tears/ticket/warranty/{id}/reject` | رفض طلب ضمان مع سبب | أي مستخدم مسجّل | ✅ |
| 10 | GET | `/api/v1/tears/ticket/support/count` | عدد تذاكر الدعم | أي مستخدم مسجّل | ✅ |
| 11 | GET | `/api/v1/tears/ticket/support/employees` | موظفو الدعم | أي مستخدم مسجّل | ✅ |
| 12 | GET | `/api/v1/tears/ticket/support/employees/search` | بحث موظفي الدعم | أي مستخدم مسجّل | ✅ |
| 13 | GET | `/api/v1/tears/ticket/support/tickets/search` | بحث التذاكر | أي مستخدم مسجّل | ✅ |

### POST /api/v1/tears/ticket/creat

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء تذكرة دعم (فني فقط؛ اسم المسار creat كما في الكود) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`CreateTicketDto`](DTO_AND_ENUM_REFERENCE.md#createticketdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `requestId`: Integer **مطلوب**<br>`problemType`: TicketProblemType (UNCLEAR_DIAGNOSIS, MECHANICAL, ELECTRICAL, AC_COOLING, TIRES_BRAKES, PERIODIC_MAINTENANCE, BODY_DAMAGE, OTHER, CUSTOMER_REAPPROVAL, CUSTOMER_UNREACHABLE, STAGE_ROLLBACK, PARTS_REPRICING) **مطلوب**<br>`priority`: TicketPriority (URGENT, IMPORTANT, NOT_URGENT) **مطلوب**<br>`description`: String **مطلوب** @Size(max = 1000)<br>`reportId`: Integer<br>`partId`: Integer<br>`targetStage`: StaffRequestStatus (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED)<br>`rollbackReason`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ غرفة دردشة؛ إشعار الإدارة/الدعم؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:27` |

### GET /api/v1/tears/ticket/ticket/{ticketId}/room

| البند | القيمة |
|---|---|
| الوظيفة | غرفة دردشة التذكرة |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | ticketId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:40` |

### GET /api/v1/tears/ticket/my

| البند | القيمة |
|---|---|
| الوظيفة | تذاكري |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:60` |

### GET /api/v1/tears/ticket/details/{ticketId}

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل تذكرة |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | ticketId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:74` |

### PUT /api/v1/tears/ticket/update/{ticketId}/status

| البند | القيمة |
|---|---|
| الوظيفة | تغيير حالة تذكرة (الدعم) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | ticketId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`UpdateTicketStatusDto`](DTO_AND_ENUM_REFERENCE.md#updateticketstatusdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `status`: TicketStatus (ACTIVE, IN_PROGRESS, SOLVED) **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:90` |

### GET /api/v1/tears/ticket/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث تذكرة برقم الطلب |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | orderNumber:String |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:109` |

### GET /api/v1/tears/ticket/support/all-ticket

| البند | القيمة |
|---|---|
| الوظيفة | كل التذاكر لموظف الدعم |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | status:TicketStatus (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:125` |

### PUT /api/v1/tears/ticket/warranty/{id}/approve

| البند | القيمة |
|---|---|
| الوظيفة | قبول طلب ضمان (الدعم) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار WARRANTY_APPROVED؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:137` |

### PUT /api/v1/tears/ticket/warranty/{id}/reject

| البند | القيمة |
|---|---|
| الوظيفة | رفض طلب ضمان مع سبب |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`RejectWarrantyDto`](DTO_AND_ENUM_REFERENCE.md#rejectwarrantydto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `reason`: String<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار WARRANTY_REJECTED؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:157` |

### GET /api/v1/tears/ticket/support/count

| البند | القيمة |
|---|---|
| الوظيفة | عدد تذاكر الدعم |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:179` |

### GET /api/v1/tears/ticket/support/employees

| البند | القيمة |
|---|---|
| الوظيفة | موظفو الدعم |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:191` |

### GET /api/v1/tears/ticket/support/employees/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث موظفي الدعم |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | q:String |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:204` |

### GET /api/v1/tears/ticket/support/tickets/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث التذاكر |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | q:String |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `TicketController.java:220` |

## فواتير الشراء والإصلاح Invoices

المصدر: `src/main/java/org/example/tears/Controller/InvoiceController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/invoices/request/{requestId}` | فواتير الشراء/الإصلاح لطلب (للموظف الرافع والإدارة) | أي مستخدم مسجّل | ✅ |
| 2 | GET | `/api/v1/tears/invoices/{invoiceId}` | بيانات فاتورة | أي مستخدم مسجّل | ✅ |
| 3 | GET | `/api/v1/tears/invoices/{invoiceId}/download` | تنزيل ملف الفاتورة | أي مستخدم مسجّل | ✅ |

### GET /api/v1/tears/invoices/request/{requestId}

| البند | القيمة |
|---|---|
| الوظيفة | فواتير الشراء/الإصلاح لطلب (للموظف الرافع والإدارة) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `InvoiceController.java:24` |

### GET /api/v1/tears/invoices/{invoiceId}

| البند | القيمة |
|---|---|
| الوظيفة | بيانات فاتورة |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | invoiceId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `InvoiceController.java:30` |

### GET /api/v1/tears/invoices/{invoiceId}/download

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل ملف الفاتورة |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | invoiceId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | ملف |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `InvoiceController.java:36` |

## لوحة الإدارة Admin Dashboard

المصدر: `src/main/java/org/example/tears/Controller/AdminController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/dashboard/get` | بيانات لوحة التحكم العامة | ADMIN | ⚠️ |
| 2 | PUT | `/api/v1/tears/dashboard/admin/reset-password` | تعيين كلمة مرور أي حساب ADMIN بالبريد (بلا كلمة المرور القديمة) | ADMIN | ⚠️ |
| 3 | GET | `/api/v1/tears/dashboard/all/requests` | كل الطلبات (ملخص) | ADMIN | ✅ |
| 4 | GET | `/api/v1/tears/dashboard/requests/unassigned` | الطلبات غير المسندة | ADMIN | ✅ |
| 5 | POST | `/api/v1/tears/dashboard/assign` | إسناد طلب (requestId و employeeId كـ query) | ADMIN | ↩️ |
| 6 | GET | `/api/v1/tears/dashboard/all/employees` | قائمة الموظفين | ADMIN | ✅ |
| 7 | GET | `/api/v1/tears/dashboard/employees` | لوحة الموظفين مع بحث | ADMIN | ✅ |
| 8 | GET | `/api/v1/tears/dashboard/requests/search` | بحث في الطلبات | ADMIN | ✅ |
| 9 | GET | `/api/v1/tears/dashboard/stats` | إحصاءات لوحة التحكم حسب القسم | ADMIN | ✅ |
| 10 | GET | `/api/v1/tears/dashboard/items` | عناصر لوحة التحكم حسب القسم والحالة | ADMIN | ✅ |
| 11 | GET | `/api/v1/tears/dashboard/contact` | بيانات التواصل لعنصر (itemType + itemId) | ADMIN | ✅ |
| 12 | POST | `/api/v1/tears/dashboard/admin/assign` | إسناد طلب (نسخة أخرى) | ADMIN | ↩️ |
| 13 | POST | `/api/v1/tears/dashboard/admin/add/employee` | إنشاء حساب موظف؛ يعيد بيانات الدخول المؤقتة | ADMIN | ✅ |
| 14 | PUT | `/api/v1/tears/dashboard/admin/employees/{id}/deactivate` | تعطيل موظف | ADMIN | ⚠️ |
| 15 | POST | `/api/v1/tears/dashboard/admin/migrate-legacy-rooms` | ترحيل غرف دردشة قديمة (عملية صيانة) | ADMIN | 🔧 |
| 16 | GET | `/api/v1/tears/dashboard/statistics` | إحصاءات زمنية (هجري/ميلادي، شهور/أيام) | ADMIN | ✅ |
| 17 | GET | `/api/v1/tears/dashboard/employees/{employeeId}/completed-requests` | طلبات الموظف المكتملة | ADMIN | ✅ |
| 18 | GET | `/api/v1/tears/dashboard/employees/{employeeId}/assigned-requests` | طلبات الموظف المسندة حاليًا | ADMIN | ✅ |

### GET /api/v1/tears/dashboard/get

| البند | القيمة |
|---|---|
| الوظيفة | بيانات لوحة التحكم العامة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AdminController.java:35` |

### PUT /api/v1/tears/dashboard/admin/reset-password

| البند | القيمة |
|---|---|
| الوظيفة | تعيين كلمة مرور أي حساب ADMIN بالبريد (بلا كلمة المرور القديمة) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`ResetAdminPasswordDto`](DTO_AND_ENUM_REFERENCE.md#resetadminpassworddto) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `email`: String **مطلوب**<br>`newPassword`: String **مطلوب**<br>`confirmPassword`: String **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AdminController.java:45` |

### GET /api/v1/tears/dashboard/all/requests

| البند | القيمة |
|---|---|
| الوظيفة | كل الطلبات (ملخص) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`RequestSummaryDto`](DTO_AND_ENUM_REFERENCE.md#requestsummarydto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`stage`: String<br>`customerName`: String<br>`customerPhone`: String<br>`assignedTechnician`: String<br>`serviceName`: String<br>`city`: String<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:57` |

### GET /api/v1/tears/dashboard/requests/unassigned

| البند | القيمة |
|---|---|
| الوظيفة | الطلبات غير المسندة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`RequestSummaryDto`](DTO_AND_ENUM_REFERENCE.md#requestsummarydto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`stage`: String<br>`customerName`: String<br>`customerPhone`: String<br>`assignedTechnician`: String<br>`serviceName`: String<br>`city`: String<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:62` |

### POST /api/v1/tears/dashboard/assign

| البند | القيمة |
|---|---|
| الوظيفة | إسناد طلب (requestId و employeeId كـ query) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | requestId:Integer, employeeId:Integer |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ↩️ مسار قديم يوجد بديله |
| اختبار | — |
| المصدر | `AdminController.java:67` |

### GET /api/v1/tears/dashboard/all/employees

| البند | القيمة |
|---|---|
| الوظيفة | قائمة الموظفين |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`EmployeeListDto`](DTO_AND_ENUM_REFERENCE.md#employeelistdto)> |
| حقول الرد | `empId`: Integer<br>`fullName`: String<br>`employeeCode`: String<br>`email`: String<br>`phone`: String<br>`city`: String<br>`jobTitle`: JobTitle (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN)<br>`status`: String<br>`joinedAt`: LocalDateTime<br>`completedRequests`: Long<br>`assignedRequests`: Long<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:74` |

### GET /api/v1/tears/dashboard/employees

| البند | القيمة |
|---|---|
| الوظيفة | لوحة الموظفين مع بحث |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | search:String (optional) |
| Request Body | — |
| Response 200 | [`EmployeeDashboardDto`](DTO_AND_ENUM_REFERENCE.md#employeedashboarddto) |
| حقول الرد | `totalEmployees`: Long<br>`technicians`: Long<br>`pricingEmployees`: Long<br>`customerServiceEmployees`: Long<br>`employees`: List<EmployeeListDto><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:79` |

### GET /api/v1/tears/dashboard/requests/search

| البند | القيمة |
|---|---|
| الوظيفة | بحث في الطلبات |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | search:String (optional) |
| Request Body | — |
| Response 200 | List<[`RequestSummaryDto`](DTO_AND_ENUM_REFERENCE.md#requestsummarydto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`stage`: String<br>`customerName`: String<br>`customerPhone`: String<br>`assignedTechnician`: String<br>`serviceName`: String<br>`city`: String<br>`createdAt`: LocalDateTime<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:88` |

### GET /api/v1/tears/dashboard/stats

| البند | القيمة |
|---|---|
| الوظيفة | إحصاءات لوحة التحكم حسب القسم |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | section:DashboardSection (optional default=ALL) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:97` |

### GET /api/v1/tears/dashboard/items

| البند | القيمة |
|---|---|
| الوظيفة | عناصر لوحة التحكم حسب القسم والحالة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | section:DashboardSection (optional default=ALL), status:String (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:112` |

### GET /api/v1/tears/dashboard/contact

| البند | القيمة |
|---|---|
| الوظيفة | بيانات التواصل لعنصر (itemType + itemId) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | itemType:String, itemId:Integer |
| Request Body | — |
| Response 200 | [`DashboardContactResponseDto`](DTO_AND_ENUM_REFERENCE.md#dashboardcontactresponsedto) |
| حقول الرد | `itemType`: String<br>`contacts`: List<ContactInfoDto><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة؛ يكشف بيانات تواصل العميل للأدمن |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:136` |

### POST /api/v1/tears/dashboard/admin/assign

| البند | القيمة |
|---|---|
| الوظيفة | إسناد طلب (نسخة أخرى) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | requestId:Integer, employeeId:Integer |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ↩️ مسار قديم يوجد بديله |
| اختبار | — |
| المصدر | `AdminController.java:146` |

### POST /api/v1/tears/dashboard/admin/add/employee

| البند | القيمة |
|---|---|
| الوظيفة | إنشاء حساب موظف؛ يعيد بيانات الدخول المؤقتة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`AdminCreateEmployeeDTO`](DTO_AND_ENUM_REFERENCE.md#admincreateemployeedto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `fullName`: String<br>`fullNameAr`: String<br>`phoneNumber`: String<br>`jobTitle`: JobTitle (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN)<br>`city`: EmployeeCity (MAKKAH, JEDDAH)<br>`employeeRole`: EmployeeRole (TECHNICIAN, PRICING, SUPPORT, ADMIN)<br> |
| Response 200 | [`EmployeeLoginInfo`](DTO_AND_ENUM_REFERENCE.md#employeelogininfo) |
| حقول الرد | `fullName`: String<br>`fullNameAr`: String<br>`email`: String<br>`tempPassword`: String<br>`phoneNumber`: String<br>`jobTitle`: JobTitle (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN)<br>`city`: EmployeeCity (MAKKAH, JEDDAH)<br>`employeeCode`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: user + employee |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:160` |

### PUT /api/v1/tears/dashboard/admin/employees/{id}/deactivate

| البند | القيمة |
|---|---|
| الوظيفة | تعطيل موظف |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | id:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AdminController.java:170` |

### POST /api/v1/tears/dashboard/admin/migrate-legacy-rooms

| البند | القيمة |
|---|---|
| الوظيفة | ترحيل غرف دردشة قديمة (عملية صيانة) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | — |
| المصدر | `AdminController.java:176` |

### GET /api/v1/tears/dashboard/statistics

| البند | القيمة |
|---|---|
| الوظيفة | إحصاءات زمنية (هجري/ميلادي، شهور/أيام) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | calendar:String (optional default=hijri), view:String (optional default=months), year:Integer (optional), month:Integer (optional) |
| Request Body | — |
| Response 200 | [`StatisticsDto`](DTO_AND_ENUM_REFERENCE.md#statisticsdto) |
| حقول الرد | `totalOrders`: Long<br>`ordersGrowthPercentage`: BigDecimal<br>`revenue`: BigDecimal<br>`revenueGrowthPercentage`: BigDecimal<br>`newCustomers`: Long<br>`activeCustomers`: Long<br>`monthlyStatistics`: List<MonthlyStatisticsDto><br>`hourlyOrders`: List<HourlyOrdersDto><br>`availableYears`: List<Integer><br>`period`: PeriodDto<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:187` |

### GET /api/v1/tears/dashboard/employees/{employeeId}/completed-requests

| البند | القيمة |
|---|---|
| الوظيفة | طلبات الموظف المكتملة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | employeeId:Integer |
| Query Parameters | search:String (optional) |
| Request Body | — |
| Response 200 | List<[`EmployeeCompletedRequestDto`](DTO_AND_ENUM_REFERENCE.md#employeecompletedrequestdto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`serviceName`: String<br>`customerName`: String<br>`city`: String<br>`completedAt`: LocalDateTime<br>`status`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:212` |

### GET /api/v1/tears/dashboard/employees/{employeeId}/assigned-requests

| البند | القيمة |
|---|---|
| الوظيفة | طلبات الموظف المسندة حاليًا |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | employeeId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`EmployeeAssignedRequestDto`](DTO_AND_ENUM_REFERENCE.md#employeeassignedrequestdto)> |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`serviceName`: String<br>`customerName`: String<br>`customerPhone`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminController.java:222` |

## إسناد الطلبات Admin Assignments

المصدر: `src/main/java/org/example/tears/Controller/AdminAssignmentController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/admin/assignments/{requestId}/{employeeId}` | إسناد طلب لموظف (فني/تسعير/دعم حسب دور الموظف) | ADMIN | ✅ |
| 2 | POST | `/api/v1/tears/admin/assignments/test/{requestId}/{employeeId}` | نسخة «Test Mode» مطابقة للإسناد العادي | ADMIN | 🔧 |
| 3 | PUT | `/api/v1/tears/admin/assignments/{requestId}/technician` | تغيير الفني المسؤول عن الطلب | ADMIN | ✅ |
| 4 | PUT | `/api/v1/tears/admin/assignments/{requestId}/pricing-employee` | تغيير موظف التسعير المسؤول | ADMIN | ✅ |

### POST /api/v1/tears/admin/assignments/{requestId}/{employeeId}

| البند | القيمة |
|---|---|
| الوظيفة | إسناد طلب لموظف (فني/تسعير/دعم حسب دور الموظف) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, employeeId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: تحديث الطلب + سجل الإسناد؛ إشعار للموظف؛ WS للموظف |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | ----------------------- إسناد يدوي ----------------------- |
| المصدر | `AdminAssignmentController.java:26` |

### POST /api/v1/tears/admin/assignments/test/{requestId}/{employeeId}

| البند | القيمة |
|---|---|
| الوظيفة | نسخة «Test Mode» مطابقة للإسناد العادي |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, employeeId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | نفس السابق |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | — |
| المصدر | `AdminAssignmentController.java:37` |

### PUT /api/v1/tears/admin/assignments/{requestId}/technician

| البند | القيمة |
|---|---|
| الوظيفة | تغيير الفني المسؤول عن الطلب |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AdminEmployeeAssignmentDto`](DTO_AND_ENUM_REFERENCE.md#adminemployeeassignmentdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `employeeId`: Integer **مطلوب**<br>`reason`: String **مطلوب** @Size(max = 1000)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار للفني الجديد؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminAssignmentController.java:46` |

### PUT /api/v1/tears/admin/assignments/{requestId}/pricing-employee

| البند | القيمة |
|---|---|
| الوظيفة | تغيير موظف التسعير المسؤول |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AdminEmployeeAssignmentDto`](DTO_AND_ENUM_REFERENCE.md#adminemployeeassignmentdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `employeeId`: Integer **مطلوب**<br>`reason`: String **مطلوب** @Size(max = 1000)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminAssignmentController.java:56` |

## إدارة الطلبات والتقارير Admin Requests

المصدر: `src/main/java/org/example/tears/Controller/AdminRequestReportController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/tears/admin/requests/{requestId}/reports/send` | إرسال تقرير التسعير للعميل من الإدارة | ADMIN | ✅ |
| 2 | GET | `/api/v1/tears/admin/requests/{requestId}/cycles` | دورات الفحص/الإصلاح/التسعير للطلب | ADMIN | ✅ |
| 3 | GET | `/api/v1/tears/admin/requests/{requestId}/purchase` | مهمة الشراء وفواتيرها | ADMIN | ✅ |
| 4 | PUT | `/api/v1/tears/admin/requests/{requestId}/status-override` | فرض حالة موظف على الطلب (تجاوز إداري) | ADMIN | ⚠️ |
| 5 | GET | `/api/v1/tears/admin/requests/{requestId}/parts` | قطع الطلب | ADMIN | ✅ |
| 6 | POST | `/api/v1/tears/admin/requests/{requestId}/parts` | إضافة قطع من الإدارة | ADMIN | ✅ |
| 7 | PUT | `/api/v1/tears/admin/requests/{requestId}/parts/{partId}` | تعديل قطعة من الإدارة | ADMIN | ✅ |
| 8 | DELETE | `/api/v1/tears/admin/requests/{requestId}/parts/{partId}` | حذف قطعة من الإدارة | ADMIN | ✅ |
| 9 | GET | `/api/v1/tears/admin/requests/{requestId}/details` | تفاصيل الطلب (نفس شكل تفاصيل الموظف) | ADMIN | ✅ |
| 10 | GET | `/api/v1/tears/admin/requests/{requestId}/reports` | بطاقات تقارير الطلب | ADMIN | ✅ |
| 11 | GET | `/api/v1/tears/admin/requests/{requestId}/reports/{reportId}/preview` | معاينة إصدار تقرير | ADMIN | ✅ |
| 12 | GET | `/api/v1/tears/admin/requests/{requestId}/reports/{reportId}/download` | تنزيل إصدار تقرير PDF | ADMIN | ✅ |

### POST /api/v1/tears/admin/requests/{requestId}/reports/send

| البند | القيمة |
|---|---|
| الوظيفة | إرسال تقرير التسعير للعميل من الإدارة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ إشعار للعميل؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| تعليق في الكود | الإدارة ترسل تقرير التسعير (آخر إصدار) للعميل، ومنها إعادة الإرسال بعد معالجة تذكرة |
| المصدر | `AdminRequestReportController.java:47` |

### GET /api/v1/tears/admin/requests/{requestId}/cycles

| البند | القيمة |
|---|---|
| الوظيفة | دورات الفحص/الإصلاح/التسعير للطلب |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:54` |

### GET /api/v1/tears/admin/requests/{requestId}/purchase

| البند | القيمة |
|---|---|
| الوظيفة | مهمة الشراء وفواتيرها |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:60` |

### PUT /api/v1/tears/admin/requests/{requestId}/status-override

| البند | القيمة |
|---|---|
| الوظيفة | فرض حالة موظف على الطلب (تجاوز إداري) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AdminRequestStatusOverrideDto`](DTO_AND_ENUM_REFERENCE.md#adminrequeststatusoverridedto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `status`: StaffRequestStatus (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) **مطلوب**<br>`reason`: String **مطلوب** @Size(max = 1000)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل؛ WS |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:66` |

### GET /api/v1/tears/admin/requests/{requestId}/parts

| البند | القيمة |
|---|---|
| الوظيفة | قطع الطلب |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`PartsDetailsDto`](DTO_AND_ENUM_REFERENCE.md#partsdetailsdto) |
| حقول الرد | `notes`: List<RequestNoteDTO><br>`parts`: List<PartReportDto><br>`pricingStatus`: PricingStatus (NEW, PRICING, PRICED, PURCHASING, DUNE)<br>`totalParts`: Integer<br>`totalLabor`: Integer<br>`totalPartsPrice`: Integer<br>`grandTotal`: Integer<br>`priced`: Boolean<br>`discountAmount`: Double<br>`vatAmount`: Double<br>`totalWithVat`: Double<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:77` |

### POST /api/v1/tears/admin/requests/{requestId}/parts

| البند | القيمة |
|---|---|
| الوظيفة | إضافة قطع من الإدارة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AddPartsDto`](DTO_AND_ENUM_REFERENCE.md#addpartsdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `generalNote`: String<br>`parts`: List<PartDto> **مطلوب**<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل تغييرات القطع |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:82` |

### PUT /api/v1/tears/admin/requests/{requestId}/parts/{partId}

| البند | القيمة |
|---|---|
| الوظيفة | تعديل قطعة من الإدارة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, partId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AdminPartDto`](DTO_AND_ENUM_REFERENCE.md#adminpartdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `name`: String<br>`type`: String<br>`quantity`: Integer<br>`laborCost`: Integer<br>`notes`: String<br>`finalPrice`: Integer<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:91` |

### DELETE /api/v1/tears/admin/requests/{requestId}/parts/{partId}

| البند | القيمة |
|---|---|
| الوظيفة | حذف قطعة من الإدارة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, partId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB + سجل |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:101` |

### GET /api/v1/tears/admin/requests/{requestId}/details

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل الطلب (نفس شكل تفاصيل الموظف) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | [`EmployeeRequestDetailsDto`](DTO_AND_ENUM_REFERENCE.md#employeerequestdetailsdto) |
| حقول الرد | `id`: Integer<br>`orderNumber`: String<br>`status`: String<br>`serviceOption`: String<br>`customerName`: String<br>`customerPhone`: String<br>`carModelName`: String<br>`carModelNameAr`: String<br>`plateNumberArabic`: String<br>`plateNumberEnglish`: String<br>`address`: String<br>`locationTitle`: String<br>`locationLatitude`: Double<br>`locationLongitude`: Double<br>`googleMapsUrl`: String<br>`appointmentDate`: LocalDate<br>`appointmentTime`: LocalTime<br>`city`: String<br>`images`: List<RequestImageDto><br>`timeline`: List<TimelineItemDto><br>`notes`: List<RequestNoteDTO><br>`reports`: List<EmployeeReportCardDto><br>`activityTimeline`: List<EmployeeRequestActivityDto><br>`receivingImagesCount`: int<br>`minimumReceivingImages`: int<br>`canCompleteReceiving`: boolean<br>`canUploadReceivingImages`: boolean<br>`canStartInspection`: boolean<br>`problemDescription`: String<br>`createdAt`: LocalDateTime<br>`customerSelectedDelivery`: Boolean<br>`deliveryDate`: LocalDate<br>`deliveryTime`: LocalTime<br>`deliveryDay`: String<br>`deliveryLocation`: String<br>`customerApproved`: Boolean<br>`initialPaid`: boolean<br>`finalPaid`: boolean<br>`paymentStatus`: PaymentStatus (PENDING, INITIATED, PAID, EXPIRED, FAILED, REFUNDED)<br>`paymentMethod`: PaymentMethod (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON)<br>`originalPrice`: Double<br>`discount`: Double<br>`vatAmount`: Double<br>`initialPaymentAmount`: Double<br>`finalPrice`: Integer<br>`remainingAmount`: Double<br>`couponValid`: Boolean<br>`pricingEmployeeName`: String<br>`pricingEmployeePhone`: String<br>`partsRegistered`: boolean<br>`partsCount`: int<br>`imagesCount`: int<br>`pricingEmployeeSelected`: boolean<br>`canSendToPricing`: boolean<br>`warrantyRequest`: Boolean<br>`warrantyStatus`: WarrantyStatus (REQUEST_SENT, PENDING_REVIEW, APPROVED, REJECTED, RECEIVED, INSPECTION, REPAIRING, TESTING, DELIVERY_IN_PROGRESS, DELIVERED)<br>`warrantyDescription`: String<br>`warrantyImages`: List<WarrantyImageResponseDto><br>`warrantyTimeline`: List< EmployeeWarrantyStatusHistoryDto><br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminRequestReportController.java:110` |

### GET /api/v1/tears/admin/requests/{requestId}/reports

| البند | القيمة |
|---|---|
| الوظيفة | بطاقات تقارير الطلب |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | List<[`EmployeeReportCardDto`](DTO_AND_ENUM_REFERENCE.md#employeereportcarddto)> |
| حقول الرد | `reportId`: Integer<br>`reportName`: String<br>`reportNumber`: String<br>`version`: Integer<br>`versionType`: ReportVersionType (PRICING, CUSTOMER_MODIFICATION)<br>`status`: String<br>`createdAt`: LocalDateTime<br>`latest`: Boolean<br>`sent`: Boolean<br>`previewUrl`: String<br>`fileUrl`: String<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `AdminRequestReportController.java:115` |

### GET /api/v1/tears/admin/requests/{requestId}/reports/{reportId}/preview

| البند | القيمة |
|---|---|
| الوظيفة | معاينة إصدار تقرير |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `AdminRequestReportController.java:120` |

### GET /api/v1/tears/admin/requests/{requestId}/reports/{reportId}/download

| البند | القيمة |
|---|---|
| الوظيفة | تنزيل إصدار تقرير PDF |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | requestId:Integer, reportId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | ملف ثنائي (PDF/صورة) مع `Content-Disposition` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة؛ يعيد ملف |
| الحالة | ✅ جاهز للربط |
| اختبار | MockMvc (أمان/سلوك Controller) |
| المصدر | `AdminRequestReportController.java:129` |

## تذاكر الإدارة Admin Tickets

المصدر: `src/main/java/org/example/tears/Controller/AdminTicketController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/admin/tickets` | قائمة التذاكر (فلترة بالحالة) | ADMIN | ✅ |
| 2 | GET | `/api/v1/tears/admin/tickets/{ticketId}` | تفاصيل تذكرة | ADMIN | ✅ |
| 3 | PUT | `/api/v1/tears/admin/tickets/{ticketId}/status` | تغيير حالة تذكرة | ADMIN | ✅ |

### GET /api/v1/tears/admin/tickets

| البند | القيمة |
|---|---|
| الوظيفة | قائمة التذاكر (فلترة بالحالة) |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | status:TicketStatus (optional) |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminTicketController.java:25` |

### GET /api/v1/tears/admin/tickets/{ticketId}

| البند | القيمة |
|---|---|
| الوظيفة | تفاصيل تذكرة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | ticketId:Integer |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminTicketController.java:30` |

### PUT /api/v1/tears/admin/tickets/{ticketId}/status

| البند | القيمة |
|---|---|
| الوظيفة | تغيير حالة تذكرة |
| الوصول الفعلي | ADMIN – `@PreAuthorize(hasRole('ADMIN'))` |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | ticketId:Integer |
| Query Parameters | — |
| Request Body (JSON) | [`AdminTicketStatusDto`](DTO_AND_ENUM_REFERENCE.md#adminticketstatusdto) – يُتحقق منه (`@Valid`) |
| حقول الجسم | `status`: TicketStatus (ACTIVE, IN_PROGRESS, SOLVED) **مطلوب**<br>`accepted`: Boolean<br>`decisionNote`: String @Size(max = 500)<br> |
| Response 200 | `ApiResponse` (`data` حسب العملية) |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB؛ WS |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `AdminTicketController.java:35` |

## إعدادات بوابات الدفع Payment Settings

المصدر: `src/main/java/org/example/tears/Controller/PaymentSettingController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/admin/payment-settings/save` | حفظ مفاتيح بوابة دفع (apiKey/secretKey) | ADMIN | ⚠️ |
| 2 | GET | `/admin/payment-settings/{provider}` | قراءة إعداد بوابة دفع (يعيد secretKey كما هو) | ADMIN | ⚠️ |

### POST /admin/payment-settings/save

| البند | القيمة |
|---|---|
| الوظيفة | حفظ مفاتيح بوابة دفع (apiKey/secretKey) |
| الوصول الفعلي | ADMIN |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body (JSON) | [`PaymentGatewaySetting`](DTO_AND_ENUM_REFERENCE.md#paymentgatewaysetting) – **بدون `@Valid`**: قيود الحقول لا تُطبَّق تلقائيًا |
| حقول الجسم | `id`: Integer<br>`provider`: String<br>`apiKey`: String<br>`secretKey`: String<br>`enabled`: boolean<br> |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | DB: أسرار |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `PaymentSettingController.java:17` |

### GET /admin/payment-settings/{provider}

| البند | القيمة |
|---|---|
| الوظيفة | قراءة إعداد بوابة دفع (يعيد secretKey كما هو) |
| الوصول الفعلي | ADMIN |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | provider:String |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة أسرار |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `PaymentSettingController.java:22` |

## المحتوى Content

المصدر: `src/main/java/org/example/tears/Controller/ContentController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/tears/content/terms` | الشروط والأحكام (عربي) | عام (بدون توكن) | ✅ |
| 2 | GET | `/api/v1/tears/content/terms-en` | الشروط والأحكام (إنجليزي) | عام (بدون توكن) | ✅ |
| 3 | GET | `/api/v1/tears/content/privacy` | سياسة الخصوصية للعميل (عربي) | عام (بدون توكن) | ✅ |
| 4 | GET | `/api/v1/tears/content/privacy-en` | سياسة الخصوصية للعميل (إنجليزي) | عام (بدون توكن) | ✅ |
| 5 | GET | `/api/v1/tears/content/privacy_policy_em` | سياسة خصوصية الموظفين (عربي) | عام (بدون توكن) | ✅ |
| 6 | GET | `/api/v1/tears/content/privacy_policy_em_en` | سياسة خصوصية الموظفين (إنجليزي) | عام (بدون توكن) | ✅ |
| 7 | GET | `/api/v1/tears/content/faqs` | الأسئلة الشائعة (عربي) | عام (بدون توكن) | ✅ |
| 8 | GET | `/api/v1/tears/content/faqs-en` | الأسئلة الشائعة (إنجليزي) | عام (بدون توكن) | ✅ |

### GET /api/v1/tears/content/terms

| البند | القيمة |
|---|---|
| الوظيفة | الشروط والأحكام (عربي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:17` |

### GET /api/v1/tears/content/terms-en

| البند | القيمة |
|---|---|
| الوظيفة | الشروط والأحكام (إنجليزي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:33` |

### GET /api/v1/tears/content/privacy

| البند | القيمة |
|---|---|
| الوظيفة | سياسة الخصوصية للعميل (عربي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:49` |

### GET /api/v1/tears/content/privacy-en

| البند | القيمة |
|---|---|
| الوظيفة | سياسة الخصوصية للعميل (إنجليزي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:65` |

### GET /api/v1/tears/content/privacy_policy_em

| البند | القيمة |
|---|---|
| الوظيفة | سياسة خصوصية الموظفين (عربي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:81` |

### GET /api/v1/tears/content/privacy_policy_em_en

| البند | القيمة |
|---|---|
| الوظيفة | سياسة خصوصية الموظفين (إنجليزي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:96` |

### GET /api/v1/tears/content/faqs

| البند | القيمة |
|---|---|
| الوظيفة | الأسئلة الشائعة (عربي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:112` |

### GET /api/v1/tears/content/faqs-en

| البند | القيمة |
|---|---|
| الوظيفة | الأسئلة الشائعة (إنجليزي) |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `Map<String, Object>` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | ✅ جاهز للربط |
| اختبار | — |
| المصدر | `ContentController.java:128` |

## الاستمارة Istimara

المصدر: `src/main/java/org/example/tears/Controller/IstimaraController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | POST | `/api/vehicles/extract-istimara` | استخراج بيانات الاستمارة من صورة (multipart: file) | أي مستخدم مسجّل | ⚠️ |
| 2 | GET | `/api/vehicles/test-openai` | اختبار اتصال OpenAI (لأي مستخدم مسجل) | أي مستخدم مسجّل | ⛔ |

### POST /api/vehicles/extract-istimara

| البند | القيمة |
|---|---|
| الوظيفة | استخراج بيانات الاستمارة من صورة (multipart: file) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Multipart (multipart/form-data) | file:MultipartFile |
| Request Body | — |
| Response 200 | [`IstimaraResponse`](DTO_AND_ENUM_REFERENCE.md#istimararesponse) |
| حقول الرد | `success`: boolean<br>`data`: IstimaraData<br>`quality`: Quality<br> |
| آثار (قاعدة بيانات / إشعار / WebSocket) | خدمة خارجية OpenAI |
| الحالة | ⚠️ يحتاج اختبارًا أو تكاملًا (انظر الملاحظات) |
| اختبار | — |
| المصدر | `IstimaraController.java:23` |

### GET /api/vehicles/test-openai

| البند | القيمة |
|---|---|
| الوظيفة | اختبار اتصال OpenAI (لأي مستخدم مسجل) |
| الوصول الفعلي | أي مستخدم مسجّل |
| JWT | نعم: `Authorization: Bearer <accessToken>` |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | غير محدد في التوقيع (`ResponseEntity<?>`) – غير مؤكد؛ يحتاج تجربة |
| آثار (قاعدة بيانات / إشعار / WebSocket) | خدمة خارجية مكلفة |
| الحالة | ⛔ غير آمن – لا يُستخدم |
| اختبار | — |
| المصدر | `IstimaraController.java:167` |

## أخرى Misc

المصدر: `src/main/java/org/example/tears/Controller/HomeController.java`

| # | Method | المسار | الوظيفة | الوصول | الحالة |
|---|---|---|---|---|---|
| 1 | GET | `/` | صفحة ترحيب نصية | عام (بدون توكن) | 🔧 |

### GET /

| البند | القيمة |
|---|---|
| الوظيفة | صفحة ترحيب نصية |
| الوصول الفعلي | عام (بدون توكن) |
| JWT | لا |
| Headers إضافية | — |
| Path Variables | — |
| Query Parameters | — |
| Request Body | — |
| Response 200 | `String` |
| آثار (قاعدة بيانات / إشعار / WebSocket) | قراءة |
| الحالة | 🔧 داخلي/للخادم – لا تستدعه من التطبيق |
| اختبار | — |
| المصدر | `HomeController.java:8` |

