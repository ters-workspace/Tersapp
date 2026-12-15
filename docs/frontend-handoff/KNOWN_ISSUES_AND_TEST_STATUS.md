# المشاكل المعروفة وحالة الاختبارات والجاهزية

> **تاريخ المراجعة:** 2026-12-13. كل بند مستخرج من الكود مع مصدره. التصنيف:
> - **Critical:** يسمح بالاستيلاء على حسابات أو بيانات أو صلاحيات.
> - **High:** خطر أمني أو مالي كبير.
> - **Medium:** خلل أو عدم اتساق يؤثر على الربط.
> - **Low:** تحسينات.

## 1. المشاكل الأمنية والمنطقية

### Critical

| # | المشكلة | المصدر | الأثر | المطلوب (Backend) | أثرها على الـ Frontend |
|---|---|---|---|---|---|
| C1 | OTP ثابت `123456` لكل العمليات، وإرسال SMS معطّل | `AuthService` (Twilio معلّق) | دخول أي شخص بأي رقم جوال مسجّل، وتغيير الجوال، واستعادة كلمة المرور | تفعيل مزود SMS، مع رموز عشوائية ومدة صلاحية وحد للمحاولات | لا شيء؛ الشاشات تبقى كما هي |
| C2 | `POST /auth/dev/admin-token` عام، ويعيد توكن أدمن لحساب مضمّن في الكود | `AuthController`، `ConfigurationSecurity` (permitAll) | أي شخص يصبح أدمن | حذف المسار، أو تفعيله في ملف تطوير فقط | ⛔ لا يُستخدم |
| C3 | `DELETE /auth/dev/delete/{phone}` عام، ويحذف أي مستخدم | `AuthController` | حذف أي حساب بلا مصادقة | حذف المسار | ⛔ لا يُستخدم |
| C4 | `PUT /users/dev/make-admin/{userId}` متاح لأي مستخدم مسجّل | `UserController` | أي عميل يرقّي نفسه إلى أدمن | حذف المسار، أو تقييده بالأدمن | ⛔ لا يُستخدم |
| C5 | `DELETE /users/delete/{userId}` بلا فحص ملكية أو دور. النمط في `permitAll` بلا `/`، فهو **غير مؤكد** أنه عام | `UserController`، `ConfigurationSecurity` | حذف أي مستخدم وسياراته | تقييده بالأدمن، أو «حذف حسابي» على المستخدم الحالي | ⛔ لا يُستخدم |
| C6 | `POST /auth/employee/verify` يصدر توكنات بالبريد و OTP فقط، دون التحقق من نجاح خطوة كلمة المرور، ويعيد تفعيل الحساب المعطّل | `AuthService.verifyEmployeeOtp` | مع C1: دخول أي موظف أو أدمن بمعرفة بريده فقط | ربط الخطوتين برمز مؤقت، وعدم تغيير الحالة | استدعِ الخطوتين بالترتيب |
| C7 | الدور يُقرأ من التوكن، والحالة (`INACTIVE`) لا تُفحص، والـ Access لا يُلغى عند الخروج | `JwtAuthenticationFilter` | الموظف المعطّل يعمل حتى 6 ساعات | فحص الحالة والدور من قاعدة البيانات، أو قائمة إلغاء | — |

### High

| # | المشكلة | المصدر | ملاحظة |
|---|---|---|---|
| H1 | `POST /service-request/create` ينشئ طلبًا **بلا دفع** بحالة `REQUEST_CREATED` | `CarServiceRequestController` | يجب حذفه أو تقييده. ⛔ للـ Frontend |
| H2 | رفع ملفات الدردشة بلا فحص نوع، وكل ملفات `uploads/` عامة بلا مصادقة، منها صور الاستمارة بالبيانات الشخصية | `ChatService:406`، `FileStorageService`، `WepConfig` | قائمة أنواع مسموحة، وتخزين خاص للمستندات الشخصية |
| H3 | `FileStorageService` يعيد رابط خادم الإنتاج ثابتًا لكل البيئات | `FileStorageService:40` | جعله إعدادًا. الحل المؤقت في [UPLOADS_AND_FILES](UPLOADS_AND_FILES.md) |
| H4 | `PUT /auth/change-password` لا يطلب كلمة المرور الحالية | `AuthService.changePassword` | مع توكن مسروق يُغيَّر الحساب |
| H5 | فحص `usageLimit` و`oneTimePerUser` للكوبون غير محمي من التزامن | `CouponService.validate` | بند مفتوح. قفل على الكوبون أو قيد فريد |
| H6 | `GET /admin/payment-settings/{provider}` يعيد `secretKey` كاملًا | `PaymentSettingController` | إخفاء القيمة في الرد |
| H7 | سداد بعد انتهاء المحاولة يُخصم من العميل ولا يُنشئ طلبًا، ولا توجد أداة إدارة لرده | `PartPaymentService.markPaidAfterExpiry` | شاشة أو مهمة مراجعة واسترداد. حاليًا استعلام قراءة فقط `08_late_payments_review_readonly.sql` |
| H8 | لا استرداد للبطاقة، ولا لدفعات القطع، ولا يدويًا | `CarServiceRequestService.cancel` | الاسترداد للمحفظة فقط |
| H9 | `PUT /dashboard/admin/reset-password` يغيّر كلمة مرور أي أدمن بالبريد ويفعّله | `AdminController` | يحتاج تأكيدًا إضافيًا |

### Medium

| # | المشكلة | المصدر |
|---|---|---|
| M1 | `GET /api/vehicles/test-openai` متاح لأي مستخدم مسجّل، ويستهلك OpenAI | `IstimaraController` |
| M2 | `/notifications/admin/devices` يعيد 400 بدل 403 لغير الأدمن | `NotificationController` |
| M3 | تعدد المسارات لنفس العملية: الدفع الأولي بالمحفظة (2)، فاتورة القطع (2)، الإسناد (3 + مسار اختبار)، تقارير العميل القديمة (`requests/{reportId}/report*`) | عدة Controllers |
| M4 | أخطاء إملائية في العقد: `ticket/creat`، `pricing/.../prising`، `CAR_RESEIVE_ATTACHED`، `PricingStatus.DUNE`، `custmId` | — |
| M5 | `mobile/prepare.orderId` = رقم المحاولة أو رقم الطلب حسب الحالة | `PaymentIntentService.prepareMobilePayment` |
| M6 | `GET /auth/me` يعيد `200` مع `success:false` و`role:"GUEST"` عند عدم المصادقة | `AuthController.getMe` |
| M7 | شكل الرد غير موحد: `ApiResponse`، أو DTO مباشر، أو `ResponseEntity<?>`، أو نص. `employee/verify` يعيد التوكن بلا غلاف، بينما `customer/verify` يغلّفه | عدة Controllers |
| M8 | Endpoints بدون `@Valid` على أجسام فيها قيود (`CreateRequestStepDto`، `CreateCouponRequest`، `VerifyOtpDTO` للعميل، …)، فالقيود لا تُطبَّق تلقائيًا | انظر عمود «Request Body» في API_REFERENCE |
| M9 | `mustChangePassword` لا يظهر في أي رد | `OutDTO/LoginResponse` غير مستخدم |
| M10 | تغيير الجوال يبطل التوكن الحالي (`subject`=الجوال) دون إصدار توكن جديد | `UserService` |
| M11 | `System.out` لطباعة بيانات أثناء المصادقة، منها OTP ونتيجة مطابقة كلمة المرور | `AuthService` (السطور 70، 145، 175، 198، 221) |
| M12 | CORS يسمح بكل الأصول `*`، ونقطة WebSocket كذلك | `ConfigurationSecurity`، `WebSocketConfig` |
| M13 | الاشتراك غير المسموح في WebSocket يُتجاهل بصمت دون خطأ، فيصعب تشخيصه | `WebSocketSubscriptionGuard` |
| M14 | `APPOINTMENT_UPDATED` وعدة أنواع إشعارات معرّفة ولا تُرسل | `RealtimeEventService`، `NotificationType` |
| M15 | `paymentMethod` بالقيم `TAMARA`/`TABBY`/`BASITAH` بلا تكامل | `PaymentMethod` |
| M16 | إعدادات بوابات الدفع في لوحة الإدارة لا تؤثر على الدفع الفعلي | `PaymentSettingService` |

### Low

| # | المشكلة |
|---|---|
| L1 | `ChatMessageResponse.mine` يُحسب للمرسل في البث |
| L2 | `ValidateCouponDto.totalPrice` مُتجاهَل |
| L3 | `PAYMENT_PENDING` غير مستخدمة |
| L4 | لا Heartbeat مضبوط لـ STOMP |
| L5 | تعليقات وأكواد معلّقة كثيرة في الـ Controllers، مثل مسار `reject` القديم وتكرار `updateCar` |

## 2. أكواد الأخطاء

| HTTP | `messageKey` / `error` | متى |
|---|---|---|
| 400 | (رسالة الأعمال) | `ApiException` الافتراضي: قواعد العمل، والتحقق داخل الخدمات |
| 400 | `VALIDATION_ERROR`، `FIELD_REQUIRED`، `FIELD_INVALID`، `INVALID_DATA` | فشل `@Valid` أو بيانات غير صالحة (`AdviseController`) |
| 400 | `INVALID_PARAMETER_TYPE`، `INVALID_REQUEST_BODY`، `MISSING_PARAMETER`، `MISSING_HEADER` | نوع معامل خاطئ، أو JSON غير صالح، أو معامل أو ترويسة ناقصة |
| 405 / 415 | `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | Method أو Content-Type غير مدعوم |
| 401 | `UNAUTHENTICATED`، `ACCESS_TOKEN_INVALID`، `ACCESS_TOKEN_EXPIRED`، `USER_NOT_FOUND`، `REFRESH_TOKEN_INVALID` | المصادقة |
| 403 | `ACCESS_DENIED` | الدور غير مسموح |
| 404 | `ENDPOINT_NOT_FOUND` | مسار غير موجود |
| 409 | `DATA_CONFLICT`، `CONCURRENT_UPDATE` | تعارض قيود فريدة، أو تعديل متزامن، أو `Idempotency-Key` مكرر |
| 413 | `FILE_TOO_LARGE` | ملف > 10MB، أو طلب > 60MB |
| 500 | `INTERNAL_ERROR` | خطأ غير متوقع؛ يحدث مثلًا عند غياب Migration 07 أو 08 |

## 3. تعارضات الكود مع Swagger

| البند | التفصيل |
|---|---|
| مصدر Swagger | `springdoc` يولّد التوثيق من الكود الحالي عند التشغيل (`/v3/api-docs`)، فالعمليات نفسها متطابقة |
| ما **لا** يظهر في Swagger | (1) الصلاحية الفعلية: قواعد `ConfigurationSecurity` غير مرئية فيه. (2) نوع `data` داخل `ApiResponse`. (3) الردود من نوع `ResponseEntity<?>`. (4) فحوص الخدمات (الإسناد والملكية). (5) عمليات STOMP |
| تقرير سابق | `docs/api-testing/API_TEST_REPORT.md` (2026-12-09) أحصى 238 عملية Swagger. الكود الآن فيه 251 عملية HTTP + 3 STOMP. الفرق إضافات لاحقة، منها رصيد الكوبون والسحب والفواتير. **غير مؤكد** عدد عمليات Swagger الحالية؛ للتحقق: عدّ `paths` في `/v3/api-docs` بعد التشغيل |
| بنود أُصلحت منذ ذلك التقرير | كوبونات الإدارة صارت ADMIN فقط، و`wallet/deposit/test` صار ADMIN فقط |

## 4. حالة الاختبارات

**آخر تشغيل:** 2026-12-13، بأمر Maven دون الاتصال بالشبكة، مع استبعاد `TearsApplicationTests` لأنه يتطلب قاعدة بيانات.

**النتيجة:** `Tests run: 262, Failures: 0, Errors: 0, Skipped: 0`، و`BUILD SUCCESS`.

| فئة الاختبار | العدد | ما يغطيه |
|---|---|---|
| `PartApprovalPaymentTest` | 66 | قرارات القطع، الدفع الجزئي، الحجز، الانتهاء، السداد المتأخر |
| `PartsPricingReportCycleTest` | 24 | القطع، دورات التسعير، التقارير |
| `WalletAndInitialPaymentTest` | 24 | المحفظة، الدفعة الأولى، كوبون 100%، `Idempotency-Key` |
| `VehicleReceivingAndStatusTest` | 23 | الاستلام بالصور، والانتقالات |
| `ChatAndSocketTest` | 14 | صلاحيات الدردشة والاشتراكات |
| `ApiMessagesTest` | 12 | رسائل الأخطاء ثنائية اللغة |
| `TicketAndPricingTagTest` | 11 | التذاكر |
| `CouponRulesTest` | 9 | قواعد أنواع الكوبون والأهلية |
| `NotificationsFigmaTest` | 9 | قوالب الإشعارات |
| `RepairWorkflowGatesTest` | 9 | شروط الشراء والإصلاح والفواتير |
| `CouponControllerSecurityTest` | 7 | **MockMvc:** صلاحيات مسارات الكوبونات |
| `ReportControllerRoleSecurityTest` | 7 | **MockMvc:** صلاحيات تقارير الأدمن والعميل والموظف |
| `Service.RequestPricingServiceReportAccessTest` | 7 | الوصول للتقارير |
| `FigmaWorkflowAlignmentTest` | 5 | تطابق الحالات مع التصميم |
| `InvoiceIntegrityTest` | 5 | قيود الفواتير |
| `FinalPaymentWorkflowTest` | 4 | الدفعة النهائية |
| `NotificationRolesTest` | 4 | مستلمو الإشعارات |
| `ReceivingEndpointsRoleSecurityTest` | 4 | **MockMvc:** صلاحيات الاستلام |
| `WalletEndpointsSecurityTest` | 4 | **MockMvc:** صلاحيات المحفظة |
| `Service.RequestApprovalReportAccessTest` | 4 | الوصول لتقرير الموافقة |
| `CouponDiscountCalculationTest` | 3 | حساب الخصم |
| `CustomerRequestTimelineTest` | 3 | الخط الزمني |
| `AdminRequestManagementTest` | 2 | إدارة الطلبات |
| `AdminEmployeeReassignmentTest` | 1 | تغيير الموظف |
| `EmployeeRequestDetailsReportsTest` | 1 | تفاصيل الموظف |

**غير مختبر:**
- **لم يُختبر أي Endpoint على خادم حقيقي** (HTTP فعلي مع قاعدة بيانات)، ولا تكامل Moyasar الحقيقي، ولا FCM، ولا OpenAI.
- الاختبارات الآلية تستخدم Mocks.
- لا توجد اختبارات صلاحيات MockMvc لأغلب الـ Controllers: Auth، User، Car، Location، Notification، Chat REST، Ticket، Admin، Pricing، Payment.
- `TearsApplicationTests` لم يُشغَّل.

## 5. الجاهزية حسب الموديول

| الموديول | الحالة | ملاحظة |
|---|---|---|
| تسجيل ودخول العميل | ⚠️ يحتاج تكاملًا | الواجهة جاهزة للربط؛ OTP الحقيقي غير مفعّل (C1) |
| دخول الموظف والأدمن | ⚠️ | ثغرة C6 |
| التوكنات والتجديد | ✅ | — |
| السيارات والمواقع | ✅ | روابط الصور (H3) |
| قراءة الاستمارة (OCR) | ⚠️ | تعتمد على OpenAI؛ غير مختبرة |
| المواعيد | ✅ | — |
| إنشاء الطلب والدفع الأول بالبطاقة | ⚠️ يحتاج اختبار تكامل | مختبر بالوحدات، وغير مختبر مع Moyasar الحقيقي |
| الدفع الأول بالمحفظة | ✅ | مختبر (وحدات + MockMvc) |
| الكوبون 100% | ⚠️ | يتطلب Migration 08 |
| الكوبونات (العميل والإدارة) | ⚠️ | يتطلب Migration 07؛ H5 |
| رصيد الكوبون والسحب | ⚠️ | يتطلب 07 |
| سير عمل الفني | ✅ | مختبر بالوحدات بتوسع |
| التسعير والشراء والفواتير | ✅ | يتطلب 05 و06 |
| تقرير الموافقة ودفع القطع | ✅ / ⚠️ | منطق مختبر (66 اختبارًا)؛ Moyasar غير مختبر |
| الإلغاء والاسترداد | ✅ | للمحفظة فقط |
| الضمان | ⚠️ | لم يُراجع بعمق |
| التذاكر والدعم | ⚠️ | لم يُراجع بعمق |
| الإشعارات | ⚠️ | يتطلب 07؛ FCM غير مختبر |
| WebSocket والدردشة | ✅ / ⚠️ | الصلاحيات مختبرة؛ الرفع H2 |
| لوحة الإدارة والإحصائيات | ⚠️ | `DashboardService` لم يُراجع بعمق |
| المسارات الحساسة (dev) | ⛔ | C2–C5 |

## 6. جدول تغطية هذه المراجعة

| المكوّن | التغطية | الملاحظة |
|---|---|---|
| Controllers (24) | ✅ كاملة | كل الـ 254 عملية في API_REFERENCE (251 HTTP + 3 STOMP) |
| الأمان (`ConfigurationSecurity`، الـ JWT Filter، `@PreAuthorize`) | ✅ كاملة | — |
| DTOs (240 فئة) | ✅ مولَّدة | الحقول والقيود من الكود؛ الأمثلة مبنية على الأنواع |
| Enums (64) | ✅ كاملة | — |
| Entities (49) | ✅ قائمة | الجداول؛ الأعمدة لم تُسرد كلها |
| الـ Migrations (00–08) | ✅ ملخص | حالة التطبيق لكل بيئة غير مؤكدة |
| سير العمل والحالات | ✅ عميقة | `RequestWorkflowService` |
| الدفع والمحفظة والكوبونات | ✅ عميقة | — |
| الإشعارات وWebSocket والدردشة | ✅ عميقة | — |
| الرفع والفواتير | ✅ | — |
| الاختبارات | ✅ | تشغيل فعلي: 262 |
| `DashboardService` (الإحصائيات) | ⚠️ سطحية | أشكال الردود من الـ DTOs فقط |
| `WarrantyService` و`TicketService` (الداخلية) | ⚠️ جزئية | الانتقالات والأدوار فقط |
| `OcrService` و`OpenAiIstimaraService` | ❌ لم تُراجع | — |
| قواعد `AppointmentService` (`PENDING`، السعة) | ⚠️ جزئية | الأوقات الثابتة فقط |
| تفاصيل `UserService` (الملف الشخصي) | ⚠️ جزئية | — |
| تحويل `RequestResponseDto` الدقيق (`RequestMapper`) | ⚠️ جزئية | الحقول من الـ DTO، ومصادر القيم لم تُتتبع كلها |

## 7. ما يحتاج تعديلًا في الـ Backend قبل الإطلاق

1. **إغلاق C1–C7.**
2. **تطبيق Migrations 07 و08** على بيئة اختبار، ثم على الإنتاج.
3. **تقييد الرفع أو تخزينه بشكل خاص (H2)**، وجعل عنوان الملفات إعدادًا (H3).
4. **أداة لمراجعة السداد المتأخر واسترداده (H7)**، وإضافة الاسترداد للبطاقة إن كان مطلوبًا تجاريًا (H8).
5. **حماية حد استخدام الكوبون من التزامن (H5).**
6. **توضيح العقد:**
   - حقل `requestId` صريح في `MobilePaymentResponse`؛
   - إظهار `mustChangePassword`؛
   - توكن جديد بعد تغيير الجوال.

## 8. ما يحتاج اختبارًا

| الاختبار | المطلوب |
|---|---|
| تكامل Moyasar على بيئة Sandbox | دفعة أولى، دفعة قطع، شحن محفظة، Webhook، محاولة منتهية، سداد بعد الانتهاء |
| FCM | على جهاز حقيقي |
| OCR | للاستمارة |
| الصلاحيات عبر HTTP حقيقي | لكل دور (Guest، Customer، Technician، Pricing، Support، Admin)، على المسارات الحساسة في [AUTH_AND_PERMISSIONS](AUTH_AND_PERMISSIONS.md#6-المسارات-الحساسة-الحالة-في-النسخة-الحالية) |
| التحقق من النمط `"api/v1/tears/users/delete/**"` | بلا توكن، ببيانات وهمية |
| WebSocket | إعادة الاتصال، والاشتراكات المرفوضة |
| سيناريو ضمان كامل، ودورة تذكرة كاملة | — |
