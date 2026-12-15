# وثيقة تسليم Tears Backend إلى فريق Frontend

> **تاريخ المراجعة:** 2026-12-13 · **المصدر:** الكود الحالي في المستودع (فرع `main` مع التعديلات المحلية غير المرفوعة) · **نوع المراجعة:** قراءة وتوثيق فقط؛ لم يُعدَّل أي كود، ولم تُشغَّل أي Migration، ولم يُتصل بقاعدة البيانات.

هذا المجلد مرجع لربط تطبيق الجوال (العميل)، وتطبيق الموظفين، ولوحة الإدارة بالـ Backend. كل معلومة فيه مستخرجة من الكود. ما لم يمكن تأكيده مكتوب صراحة بعبارة **«غير مؤكد»** مع ما يلزم للتحقق.

## ⚠️ اقرأ هذا أولًا

1. **النظام غير جاهز للإنتاج أمنيًا.** هناك 7 مشاكل حرجة في المصادقة والصلاحيات، منها:
   - OTP ثابت.
   - توكن أدمن متاح بلا دخول.
   - حذف مستخدمين وترقيتهم إلى أدمن.
   - تجاوز كلمة مرور الموظف.

   التفاصيل في [KNOWN_ISSUES_AND_TEST_STATUS.md](KNOWN_ISSUES_AND_TEST_STATUS.md). **لا تبنِ أي شاشة على المسارات المصنفة ⛔.**
2. **لا تعتبر الدفع ناجحًا عند عودة المستخدم من صفحة Moyasar.** النجاح يُعرف فقط من رد تأكيد الخادم، أو من حالة الطلب عبر API أو WebSocket. التفاصيل في [PAYMENTS_AND_INVOICES.md](PAYMENTS_AND_INVOICES.md).
3. **Migration 07 و 08 لم تُطبَّق على قاعدة البيانات بعد:**
   - الدفع بالكوبون (`COUPON`) يفشل قبل تطبيق 08.
   - حقول الإشعارات الإنجليزية والكوبونات الجديدة تحتاج 07.
4. **لم يُختبر أي Endpoint على خادم حقيقي بتوكن في هذه المراجعة.** نتيجة الاختبارات الآلية (262 اختبارًا ناجحًا) تخص منطق الخدمات واختبارات MockMvc فقط.

## ترتيب القراءة المقترح

| # | الملف | المحتوى |
|---|---|---|
| 1 | [README.md](README.md) | نظرة عامة، التشغيل، العناوين، ملاحظات الربط |
| 2 | [AUTH_AND_PERMISSIONS.md](AUTH_AND_PERMISSIONS.md) | الدخول، OTP، التوكنات، الأدوار، مصفوفة الصلاحيات |
| 3 | [BUSINESS_FLOWS.md](BUSINESS_FLOWS.md) | دورة الطلب والحالات والانتقالات، الضمان، التذاكر |
| 4 | [PAYMENTS_AND_INVOICES.md](PAYMENTS_AND_INVOICES.md) | Moyasar، طرق الدفع، Webhook، الدفع المرحلي، الفواتير |
| 5 | [COUPONS_AND_WALLET.md](COUPONS_AND_WALLET.md) | الكوبونات وأنواعها وتوزيعها وأهليتها، المحفظة |
| 6 | [NOTIFICATIONS_AND_WEBSOCKET.md](NOTIFICATIONS_AND_WEBSOCKET.md) | الإشعارات، STOMP، الدردشة، الأحداث |
| 7 | [UPLOADS_AND_FILES.md](UPLOADS_AND_FILES.md) | رفع الصور والملفات |
| 8 | [FRONTEND_INTEGRATION_SCENARIOS.md](FRONTEND_INTEGRATION_SCENARIOS.md) | 21 سيناريو خطوة بخطوة |
| 9 | [API_REFERENCE.md](API_REFERENCE.md) | كل الـ Endpoints (254 عملية) بالتفصيل – **مولَّد من الكود** |
| 10 | [DTO_AND_ENUM_REFERENCE.md](DTO_AND_ENUM_REFERENCE.md) | كل DTOs (240) و Enums (64) – **مولَّد من الكود** |
| 11 | [DATABASE_REFERENCE.md](DATABASE_REFERENCE.md) | الجداول والعلاقات والـ Migrations 00–08 |
| 12 | [KNOWN_ISSUES_AND_TEST_STATUS.md](KNOWN_ISSUES_AND_TEST_STATUS.md) | المشاكل مصنفة، الاختبارات، جدول التغطية |
| — | [frontend_api_collection.json](frontend_api_collection.json) | Postman Collection v2.1 (بدون المسارات ⛔ و🔧) |

## نظرة عامة على النظام

**Tears** خدمة صيانة سيارات. يطلب العميل الخدمة من التطبيق، فيستلم الفريق السيارة من موقعه، ثم يفحصها ويسعّر القطع، ويعرض التقرير على العميل ليوافق على كل قطعة ويدفع، ثم يصلحها ويختبرها ويسلّمها في الموعد الذي يحدده العميل. بعد التسليم يوجد ضمان لمدة 30 يومًا.

### الخدمات (`ServiceOption`)

| القيمة | الاسم | السعر الأساسي قبل الضريبة (ر.س) |
|---|---|---|
| `FULL_MAINTENANCE` | صيانة شاملة | 250 |
| `BODY_PAINT` | سمكرة ودهان | 250 |
| `ELECTRONIC_CHECK` | فحص إلكتروني | 150 |
| `ALL` | كل الخدمات – تُستخدم في الكوبونات فقط | 0 |

- **الونش الهيدروليكي** (`hydraulicTruck=true`): يضيف 100 ر.س.
- **الضريبة:** 15% تُضاف بعد ذلك.
- **الخصم:** يُحسب على السعر بعد الضريبة.

المصدر: `Enums/ServiceOption.java`، `Service/PricingCalculationService.java`.

### أنواع المستخدمين

| الدور (`UserRole`) | من هو | نوع داخلي |
|---|---|---|
| `CUSTOMER` | عميل التطبيق؛ يدخل بالجوال و OTP | — |
| `EMPLOYEE` | موظف؛ يدخل بالبريد وكلمة المرور ثم OTP | `EmployeeRole`: `TECHNICIAN` (فني/مهندس)، `PRICING` (تسعير وشراء)، `SUPPORT` (خدمة عملاء/دعم)، `ADMIN`. `JobTitle`: `TECHNICIAN`، `PRICING`، `CUSTOMER_SERVICE`، `ADMIN`. `EmployeeCity`: `MAKKAH`، `JEDDAH` |
| `ADMIN` | الإدارة؛ نفس طريقة دخول الموظف | — |

### المعمارية

```mermaid
flowchart LR
    subgraph Clients
        A[تطبيق العميل] 
        B[تطبيق الموظف]
        C[لوحة الإدارة]
    end
    A & B & C -- "REST JSON + JWT" --> API[Spring Boot :9090<br/>/api/v1/...]
    A & B & C -- "STOMP over WebSocket /chat" --> WS[Simple Broker<br/>/topic, /queue, /user]
    API --> SEC[JwtAuthenticationFilter<br/>+ ConfigurationSecurity + @PreAuthorize]
    SEC --> CTRL[24 Controllers]
    CTRL --> SVC[Services: Request/Workflow/Pricing/Parts/Approval/Payment/Wallet/Coupon/Notification/Chat/Ticket/Warranty]
    SVC --> DB[(MySQL 5.7 – JPA/Hibernate)]
    SVC --> FS[(uploads/ عام<br/>private-uploads/ خاص)]
    SVC --> MOY[Moyasar API<br/>payments + invoices]
    MOY -- "Webhook / Callback" --> API
    SVC --> FCM[Firebase FCM]
    SVC --> OAI[OpenAI / OCR<br/>قراءة الاستمارة]
    SVC -- "SimpMessagingTemplate" --> WS
```

### تدفق البيانات بين الأطراف

```mermaid
sequenceDiagram
    participant C as العميل
    participant S as الخادم
    participant T as الفني
    participant P as موظف التسعير
    participant A as الأدمن
    C->>S: دفع الدفعة الأولى (Moyasar/محفظة/كوبون 100%) = إنشاء الطلب
    S-->>A: إشعار طلب جديد
    A->>S: إسناد الطلب لفني
    T->>S: استلام السيارة (5 صور) ← RECEIVED
    T->>S: بدء الفحص ← تسجيل القطع ← إرسال للتسعير
    P->>S: تسعير القطع ← إنهاء التسعير (REPORT_WRITING)
    T->>S: إنشاء تقرير الإصلاح وإرساله
    S-->>C: إشعار: نحتاج موافقتك
    C->>S: موافقة/رفض لكل قطعة ← دفع القطع المعتمدة
    T->>S: إرسال للشراء ← (موظف التسعير يشتري ويرفع فاتورة) ← إصلاح ← اختبار
    C->>S: تحديد موعد وطريقة التسليم
    T->>S: جاري التسليم ← تم التسليم
    S-->>C: إشعار الاكتمال؛ يبدأ ضمان 30 يومًا
```

### الموديولات الرئيسية

| الموديول | Controllers | Services الرئيسية |
|---|---|---|
| المصادقة والمستخدمون | `AuthController`، `UserController` | `AuthService`، `UserService`، `JwtUtil` |
| السيارات والمواقع والاستمارة | `CarController`، `LocationController`، `IstimaraController` | `CarService`، `LocationService`، `OcrService`، `OpenAiIstimaraService` |
| طلب الصيانة (العميل) | `CarServiceRequestController`، `CustomerRequestController` | `CarServiceRequestService`، `AppointmentService`، `RequestApprovalService`، `PartApprovalService`، `WarrantyService` |
| سير العمل (الموظف) | `EmployeeRequestController`، `PricingController` | `RequestWorkflowService`، `PartsService`، `RequestPricingService`، `PricingAssignmentService`، `RepairReportService`، `RepairFlowService`، `RepairCycleService`، `VehicleReceivingImageService` |
| الدفع | `PaymentIntentController`، `WalletController` | `PaymentIntentService`، `PartPaymentService`، `WalletService` |
| الكوبونات | `CouponController` | `CouponService`، `CouponBalanceService` |
| الإشعارات واللحظي | `NotificationController` | `NotificationService`، `FcmService`، `RealtimeEventService`، `SocketService` |
| الدردشة والتذاكر | `ChatController`، `ChatSocketController`، `TicketController`، `AdminTicketController` | `ChatService`، `TicketService`، `ChatAccessPolicy` |
| الإدارة | `AdminController`، `AdminAssignmentController`، `AdminRequestReportController`، `PaymentSettingController` | `DashboardService`، `AssignmentService`، `AdminRequestManagementService`، `AdminRequestReportService` |
| الفواتير | `InvoiceController` | `InvoiceService`، `InvoiceFileStorage`، `InvoiceAccessPolicy` |
| المحتوى | `ContentController` | نصوص ثابتة |

### العلاقات الأساسية بين الكيانات (مبسطة)

```mermaid
erDiagram
    USER ||--o| CUSTOMER : "role=CUSTOMER"
    USER ||--o| EMPLOYEE : "role=EMPLOYEE/ADMIN"
    USER ||--|| WALLET : has
    WALLET ||--o{ WALLET_TRANSACTION : has
    CUSTOMER ||--o{ CAR : owns
    CUSTOMER ||--o{ LOCATION : saves
    CUSTOMER ||--o{ CAR_SERVICE_REQUEST : places
    CAR ||--o{ CAR_SERVICE_REQUEST : for
    CAR_SERVICE_REQUEST ||--o{ REQUEST_PART : "parts"
    CAR_SERVICE_REQUEST ||--o{ REQUEST_REPORT : "report versions"
    REQUEST_REPORT ||--o{ REQUEST_PART_DECISION : "customer decision per part"
    CAR_SERVICE_REQUEST ||--o{ PAYMENT_INTENTS : "payment attempts"
    PAYMENT_INTENTS ||--o{ PAYMENT_INTENT_PART : "paid parts"
    CAR_SERVICE_REQUEST ||--o{ REQUEST_INVOICE : "purchase/repair invoices"
    CAR_SERVICE_REQUEST ||--o| WARRANTY_REQUEST : warranty
    CAR_SERVICE_REQUEST ||--o{ TICKET : "support tickets"
    TICKET ||--o| CHAT_ROOM : chat
    COUPONS ||--o{ COUPON_USAGES : used
    USER ||--o{ NOTIFICATION : receives
```

## التشغيل المحلي

| البند | القيمة | المصدر |
|---|---|---|
| المنفذ | `9090` | `application.properties`: `server.port` |
| Base URL محلي | `http://localhost:9090` | — |
| Swagger UI | `http://localhost:9090/swagger-ui/index.html` (عام) | `ConfigurationSecurity` + `OpenApiConfig` |
| OpenAPI JSON | `http://localhost:9090/v3/api-docs` | — |
| WebSocket | `ws://localhost:9090/chat` (STOMP، بدون SockJS) | `WebSocketConfig` |
| الملفات العامة | `http://<host>/uploads/...` | `WepConfig` |
| حجم الرفع | 10MB للملف، و 60MB للطلب كاملًا | `spring.servlet.multipart.*` |

**ملفات الإعداد:**
- `application.properties` يستخدم `ddl-auto=update`، فيعدّل Hibernate الجداول تلقائيًا. **لا تشغّلوا التطبيق بهذا الملف على قاعدة مشتركة.**
- `application-local.properties` يستخدم `ddl-auto=none`، وهو الملف الصحيح للتطوير بعد تطبيق الـ Migrations.

**طريقة التشغيل:** تُضبط الأسرار عبر الإعدادات المحلية:
- مفتاح JWT؛
- مفاتيح Moyasar؛
- `webhookToken`؛
- مفتاح OpenAI؛
- Firebase؛
- Twilio.

هذه الوثيقة لا تحتوي أي قيمة سرية.

```powershell
./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```

> **غير مؤكد:** لم أشغّل التطبيق في هذه المراجعة. الأمر أعلاه هو الصيغة القياسية لـ Spring Boot، ويحتاج قاعدة MySQL 5.7 مطبّقًا عليها Migrations 00–08.

**ملاحظة:** `FileStorageService` يكتب في روابط الصور المرفوعة عنوان خادم الإنتاج ثابتًا، أيًا كانت البيئة. لذلك قد تشير روابط الصور في البيئة المحلية إلى خادم الإنتاج. التفاصيل في [UPLOADS_AND_FILES.md](UPLOADS_AND_FILES.md).

## أهم ملاحظات الربط

1. **شكل الردود غير موحد.**
   - بعض الـ Endpoints يعيد `ApiResponse` بالشكل `{success, message, messageKey, messageAr, messageEn, data}`.
   - وبعضها يعيد الـ DTO مباشرة، وبعضها نصًا (`"OK"`).
   - نوع الرد لكل Endpoint موثق في [API_REFERENCE.md](API_REFERENCE.md).
2. **الأخطاء:**
   - أخطاء الأعمال تعود برمز `400`، وجسمها `ApiResponse` بـ `success:false`، ورسالة `message` بلغة الطلب.
   - استخدم `messageKey` للمنطق، و`message` للعرض.
   - أخطاء الأمان (401/403) تحمل أيضًا الحقل `error`، بقيم مثل `ACCESS_TOKEN_EXPIRED` و`ACCESS_TOKEN_INVALID` و`USER_NOT_FOUND` و`UNAUTHENTICATED` و`ACCESS_DENIED`.
3. **اللغة:** أرسل `Accept-Language: en` أو `?lang=en` للإنجليزية؛ الافتراضي العربية.
4. **المبالغ:**
   - بالهللة: كل ما يخص Moyasar والمحفظة، والحقول المنتهية بـ `Halalah`، و`amount` في ردود التحضير.
   - بالريال: الحقول من نوع `Double`، مثل `totalPrice` و`finalPrice`.
5. **Enums:** تُرسل نصًا بالاسم الإنجليزي (`"APPLE_PAY"`)، ولا تُرسل النص العربي.
6. **التوكن:**
   - الـ Access صالح 6 ساعات، والـ Refresh صالح 30 يومًا.
   - عند `401` مع `ACCESS_TOKEN_EXPIRED` استدعِ `/auth/refresh` مرة واحدة ثم أعد الطلب.
   - التفاصيل في [AUTH_AND_PERMISSIONS.md](AUTH_AND_PERMISSIONS.md).
7. **اللحظي:** اشترك في `/topic/events/{userId}` و`/topic/notifications/{userId}`، وأعد الجلب عبر REST بعد كل إعادة اتصال. التفاصيل في [NOTIFICATIONS_AND_WEBSOCKET.md](NOTIFICATIONS_AND_WEBSOCKET.md).
8. **المسارات المكررة:** بعض العمليات لها أكثر من مسار، مثل:
   - الدفع بالمحفظة: `/payment/wallet/pay-request` و`/wallet/initial`.
   - الإسناد: ثلاثة مسارات.

   اعتمد المسار الموصوف ✅ في المرجع.
9. **أسماء مسارات فيها أخطاء إملائية في الكود:** `ticket/creat`، و`pricing/.../prising`، ونوع الإشعار `CAR_RESEIVE_ATTACHED`. استخدمها كما هي، فتصحيحها يغيّر العقد.
