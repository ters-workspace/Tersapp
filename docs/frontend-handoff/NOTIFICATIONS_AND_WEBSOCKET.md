# الإشعارات و WebSocket والدردشة

> **المصادر:**
> - الإشعارات: `Controller/NotificationController.java`، `Service/NotificationService.java`، `Service/FcmService.java`، `Enums/NotificationTemplate.java`، `DTO/NotificationDto.java`
> - WebSocket: `Config/WebSocketConfig.java`، `Config/JwtChannelInterceptor.java`، `Config/WebSocketSubscriptionGuard.java`، `Config/WebSocketEventListener.java`
> - اللحظي والدردشة: `Service/RealtimeEventService.java`، `Service/SocketService.java`، `Controller/ChatController.java`، `Controller/ChatSocketController.java`، `Service/ChatService.java`، `Security/ChatAccessPolicy.java`
>
> **شرط قاعدة البيانات:** الحقول `title_en` و`body_en` و`dedup_key` و`template_key`، وتحويل `type`/`category` إلى VARCHAR، كلها تحتاج **Migration 07**، ولم تُطبَّق بعد.

## الجزء الأول: الإشعارات

### 1. كيف يُرسل الإشعار

```mermaid
flowchart LR
    S[Service event] --> NS[NotificationService.send*]
    NS --> D{مكرر؟<br/>dedup_key أو نفس النص<br/>لنفس الكيان خلال دقيقتين}
    D -- نعم --> X[تجاهل]
    D -- لا --> DB[(notification)]
    DB --> E{user.notificationsEnabled?}
    E -- نعم --> WS[/topic/notifications/userId/]
    E -- نعم --> FCM[Firebase push]
    E -- لا --> Z[يُحفظ فقط]
```

| البند | التفصيل |
|---|---|
| الحفظ | دائمًا في الجدول، ولو كانت الإشعارات مُطفأة |
| منع التكرار | قيد فريد `(user_id, dedup_key)`، أو تجاهل إشعار بنفس النص لنفس الكيان خلال دقيقتين |
| شرط الإرسال اللحظي | `notificationsEnabled=true`؛ عندها يُرسل عبر WebSocket و FCM |
| تفعيل وإطفاء | `POST /api/v1/tears/users/notifications` بالجسم `{"enabled": false}` |
| اللغة | كل إشعار يُحفظ بالعربية والإنجليزية: `titleAr`/`bodyAr`/`titleEn`/`bodyEn`. `title`/`body` تُعرض بلغة الطلب (`?lang=en` أو `Accept-Language`) |

### 2. الـ Endpoints

| العملية | Endpoint | الرد |
|---|---|---|
| القائمة | `GET /api/v1/tears/notifications/my-notification?page=0&size=20&unreadOnly=false&lang=ar` | `NotificationListResponse {items: NotificationDto[], unreadCount, hasMore, nextCursor}`، مباشرة بلا غلاف. `nextCursor` = رقم الصفحة التالية |
| عدد غير المقروء | `GET /notifications/unread-count` | `ApiResponse{data: <عدد>}` |
| قراءة واحد | `PUT /notifications/notification/{id}/read` | `ApiResponse`. الإشعار يجب أن يخص المستخدم |
| قراءة الكل | `PUT /notifications/read-all` | `ApiResponse` |
| ملخص الطلب من الإشعار | `GET /notifications/notification/{id}/request-summary` | `RequestNotificationSummaryDto` |
| تسجيل جهاز FCM | `POST /notifications/device` | الجسم `{"fcmToken":"...","deviceType":"ANDROID"}`. **غير مؤكد:** القيم المقبولة لـ `deviceType`؛ النوع `String` بلا قيد |
| إلغاء تسجيل الجهاز | `DELETE /notifications/notifications/device` | الجسم `{"fcmToken":"..."}`. نلاحظ تكرار `notifications` في المسار، وهو كما في الكود |
| أجهزة المستخدمين (أدمن) | `GET /notifications/admin/devices` | يعيد 400 (وليس 403) لغير الأدمن |

### 3. شكل الإشعار (`NotificationDto`)

```json
{
  "id": 120,
  "type": "QUOTATION_SENT",
  "category": "QUOTATION",
  "title": "نحتاج موافقتك",
  "body": "...",
  "titleAr": "...", "bodyAr": "...",
  "titleEn": "...", "bodyEn": "...",
  "language": "ar",
  "templateKey": "EXTRA_COST_APPROVAL",
  "createdAt": "2026-12-13T10:00:00",
  "readStatus": "SENT",
  "readAt": null,
  "action": { "type": "OPEN_ENTITY", "entityType": "REQUEST", "entityId": 15, "section": "REQUESTS" }
}
```

**التنقل عند الضغط** (`action`):

| `action.type` | ماذا يفعل التطبيق |
|---|---|
| `OPEN_ENTITY` | افتح الكيان حسب `entityType` و`entityId` |
| `OPEN_SECTION` | افتح القسم المحدد في `section` |
| `OPEN_APP_LINK` | رابط داخلي |
| `NONE` | لا تنقّل |

- **`entityType`:** `REQUEST`، `REQUEST_REPORT`، `QUOTATION`، `PAYMENT`، `APPOINTMENT`، `SERVICE`، `CHAT`، `COUPON`، `WARRANTY`، `SUPPORT_TICKET`.
- **`section`:** `HOME`، `NOTIFICATIONS`، `REQUESTS`، `COUPONS`، `PROFILE`، `WARRANTY`، `SUPPORT`، `CHAT`.
- **`readStatus`:** `SENT`، `DELIVERED`، `READ`.

**بيانات FCM (`data`):** `notificationId`، `type`، `category`، `actionType`، `entityType`، `entityId`، `section`، وكلها نصوص. استخدمها للتنقل عند فتح الإشعار من خارج التطبيق.

### 4. جدول الإشعارات

#### أ) الإشعارات المبنية على قوالب (`NotificationTemplate`، نصوص عربية وإنجليزية ثابتة في الكود)

| `templateKey` | `type` | `category` | القسم | المستلم | متى يُرسل (الخدمة) |
|---|---|---|---|---|---|
| `CAR_ADDED` | `CAR_ADDED` | `ACCOUNT` | `PROFILE` | العميل | إضافة سيارة (`CarService`) |
| `ACCOUNT_UPDATED` | `ACCOUNT_UPDATED` | `ACCOUNT` | `PROFILE` | المستخدم | تعديل الملف (`UserService`) |
| `REQUEST_CREATED` | `REQUEST_CREATED` | `REQUEST` | `REQUESTS` | العميل | نجاح الدفعة الأولى، أي إنشاء الطلب (`PaymentIntentService`) |
| `PAYMENT_SUCCEEDED` | `PAYMENT_SUCCEEDED` | `PAYMENT` | `REQUESTS` | العميل | نجاح دفعة (`PaymentIntentService`) |
| `PAYMENT_FAILED` | `PAYMENT_FAILED` | `PAYMENT` | `REQUESTS` | العميل | فشل دفعة |
| `REQUEST_IN_PREPARATION` | `REQUEST_STATUS_CHANGED` | `REQUEST` | `REQUESTS` | العميل | اكتمال استلام السيارة بخمس صور (`RequestWorkflowService`) |
| `PROVIDER_ASSIGNED` | `REQUEST_ASSIGNED` | `REQUEST` | `REQUESTS` | العميل | إسناد فني (`AssignmentService`) |
| `SERVICE_STARTED` | `SERVICE_STARTED` | `SERVICE` | `REQUESTS` | العميل | الانتقال إلى `REPAIRING` |
| `SERVICE_COMPLETED` | `REQUEST_DELIVERED` | `SERVICE` | `REQUESTS` | العميل | الانتقال إلى `DELIVERED` |
| `REQUEST_CANCELLED` | `REQUEST_CANCELLED` | `REQUEST` | `REQUESTS` | العميل | إلغاء الطلب (`CarServiceRequestService`) |
| `REFUND_COMPLETED` | `REFUND_COMPLETED` | `PAYMENT` | `REQUESTS` | العميل | الاسترداد للمحفظة عند الإلغاء |
| `OFFER_APPROVED` | `QUOTATION_UPDATED` | `QUOTATION` | `REQUESTS` | العميل | تسجيل قرار الموافقة على القطع (`PartApprovalService`) |
| `EXTRA_COST_APPROVAL` | `QUOTATION_SENT` | `QUOTATION` | `REQUESTS` | العميل | إرسال تقرير الإصلاح للعميل (`RepairReportService`) |
| `COUPON_NEW` | `COUPON_AVAILABLE` | `COUPON` | `COUPONS` | العملاء المؤهلون | إنشاء أو تفعيل كوبون (`CouponService`) |
| `COUPON_EXPIRING` | `COUPON_EXPIRING` | `COUPON` | `COUPONS` | العملاء المؤهلون | مجدول كل ساعة |
| `COUPON_APPLIED` | `COUPON_APPLIED` | `COUPON` | `COUPONS` | العميل | تسجيل استخدام كوبون |

#### ب) إشعارات بنصوص داخل الخدمات (`templateKey = null`)

| `type` | المستلم | متى |
|---|---|---|
| `REQUEST_STATUS_CHANGED` | العميل | كل تغيير حالة ليس له قالب خاص، وتجاوز الأدمن للحالة، و«السيارة جاهزة للتسليم» |
| `REQUEST_ASSIGNED` | الموظف | إسناد طلب، أو إرسال الطلب للتسعير، أو مهمة شراء |
| `QUOTATION_UPDATED` | الفني | رفض العميل للتقرير، وانتهاء التسعير |
| `CHAT_MESSAGE_RECEIVED` | الطرف الآخر في الغرفة | رسالة دردشة جديدة |
| `SUPPORT_TICKET_CREATED` / `SUPPORT_TICKET_ACCEPTED` / `SUPPORT_TICKET_SOLVED` | الدعم والفني | دورة التذكرة |
| `WARRANTY_CREATED` / `WARRANTY_APPROVED` / `WARRANTY_REJECTED` / `WARRANTY_RECEIVED` / `WARRANTY_RECEIVING_CONFIRMED` / `WARRANTY_STATUS_UPDATED` | العميل والدعم والفني | دورة الضمان |
| `APPOINTMENT_CONFIRMED` | العميل | تأكيد موعد |

**أنواع معرّفة لا يرسلها الكود حاليًا** (لا تعتمد عليها):

| `type` | ملاحظة |
|---|---|
| `QUOTATION_CREATED`، `PAYMENT_REQUIRED`، `APPOINTMENT_RESCHEDULED`، `APPOINTMENT_CANCELLED`، `REPORT_ATTACHED`، `SERVICE_COMPLETED`، `SYSTEM_ANNOUNCEMENT` | — |
| `CAR_RESEIVE_ATTACHED` | خطأ إملائي في الاسم |

## الجزء الثاني: WebSocket (STOMP)

### 1. الاتصال

| البند | القيمة |
|---|---|
| العنوان | `ws://<host>:9090/chat` (`wss://` في الإنتاج). **STOMP خام بدون SockJS** |
| بادئة الإرسال | `/app` |
| بادئات الاشتراك | `/topic` و`/queue` و`/user` (رسائل خاصة: `/user/queue/...`) |
| المصادقة | ترويسة STOMP الأصلية في إطار `CONNECT`: `Authorization: Bearer <accessToken>`. التوكن يجب أن يكون **ACCESS** صالحًا، وإلا يُرفض الاتصال |
| Heartbeat | غير مضبوط في الخادم. **غير مؤكد** ما إذا كان الـ broker يرد بالـ heartbeat؛ اضبطه في العميل `0,0` أو اختبره |
| انتهاء التوكن | الاتصال القائم يبقى بعد انتهاء التوكن. أعد الاتصال بالتوكن الجديد بعد التجديد |

**مثال إطار CONNECT:**

```
CONNECT
accept-version:1.2
host:localhost
Authorization:Bearer eyJhbGciOi...

^@
```

**مثال بمكتبة `@stomp/stompjs`:**

```js
const client = new Client({
  brokerURL: "wss://<host>/chat",
  connectHeaders: { Authorization: `Bearer ${accessToken}` },
  reconnectDelay: 5000,
  heartbeatIncoming: 0, heartbeatOutgoing: 0,
  onConnect: () => {
    client.subscribe(`/topic/notifications/${userId}`, m => onNotification(JSON.parse(m.body)));
    client.subscribe(`/topic/events/${userId}`, m => onEvent(JSON.parse(m.body)));
    client.subscribe(`/user/queue/errors`, m => onSocketError(JSON.parse(m.body)));
    refetchEverything(); // بعد كل (إعادة) اتصال
  },
});
client.activate();
```

> `userId` هو `User.id`، ويؤخذ من `GET /auth/me` (`userId`). لا تستخدم `custmId` ولا `empId`.

### 2. الاشتراكات والصلاحيات

الاشتراك غير المسموح **يُتجاهل بصمت**: لا تصل رسائل ولا يصل خطأ. المصدر: `WebSocketSubscriptionGuard`.

| الوجهة | من يشترك | المحتوى |
|---|---|---|
| `/topic/notifications/{userId}` | صاحب الحساب | `NotificationDto` جديد |
| `/topic/events/{userId}` | صاحب الحساب | الأحداث الموحدة (القسم 3) |
| `/topic/current-orders/{userId}` | صاحب الحساب (عميل) | `CurrentRequestDto` محدّث |
| `/topic/past-orders/{userId}` | صاحب الحساب | الطلب بعد التسليم أو الإلغاء |
| `/topic/cars/{userId}` | صاحب الحساب | تحديث السيارات |
| `/topic/locations/{userId}` | صاحب الحساب | تحديث المواقع |
| `/topic/warranty/{userId}` | صاحب الحساب | قائمة الضمانات |
| `/topic/request/{requestId}` | صاحب الطلب أو الموظفون | تفاصيل الطلب للعميل |
| `/topic/report/{requestId}` | صاحب الطلب أو الموظفون | تقرير الموافقة |
| `/topic/warranty-details/{warrantyId}` | صاحب الضمان أو الموظفون | تفاصيل الضمان |
| `/topic/availability` | أي مستخدم مسجّل | المواعيد المتاحة |
| `/topic/employee-requests/{userId}` | الموظف نفسه أو الأدمن | قائمة طلبات الفني |
| `/topic/employee-request-count/{userId}` | الموظف نفسه أو الأدمن | العدد |
| `/topic/employee-tickets/{userId}` | الموظف نفسه أو الأدمن | تذاكره |
| `/topic/pricing-requests/{userId}` | الموظف نفسه أو الأدمن | طلبات التسعير |
| `/topic/employee-request-details/{requestId}` | الموظفون | تفاصيل الطلب للموظف |
| `/topic/employee-warranty-details/{warrantyId}` | الموظفون | — |
| `/topic/pricing-request-details/{requestId}` | الموظفون | — |
| `/topic/support-tickets`، `/topic/support-ticket-count` | الموظفون | قائمة الدعم وعدد تذاكره |
| `/topic/ticket-details/{ticketId}` | الموظفون | — |
| `/topic/admin/events` | ADMIN | كل الأحداث الموحدة |
| `/topic/chat/{roomId}` و`/typing` و`/read` و`/delete` | أطراف الغرفة أو ADMIN | الدردشة |
| `/user/queue/**` | الجميع (خاص بالمستخدم) | أخطاء الدردشة `/user/queue/errors` |

### 3. الأحداث الموحدة (`RealtimeEventService`)

تُرسل إلى `/topic/events/{userId}`، وإلى `/topic/admin/events`:

```json
{
  "eventId": "REQUEST_STATUS_CHANGED:REQUEST:15:REPAIRING",
  "type": "REQUEST_STATUS_CHANGED",
  "entityType": "REQUEST",
  "entityId": 15,
  "occurredAt": "2026-12-13T10:00:00",
  "data": { "...": "..." }
}
```

| `type` | متى |
|---|---|
| `REQUEST_CREATED` | إنشاء الطلب بعد الدفع |
| `REQUEST_STATUS_CHANGED` | تغيير الحالة |
| `TECHNICIAN_ASSIGNED` | إسناد فني |
| `PAYMENT_STATUS_CHANGED` | تغيّر حالة دفعة |
| `APPOINTMENT_UPDATED` | معرّف في الكود لكن **لا يُرسل حاليًا** (لا يوجد استدعاء له) |

**التعامل مع الأحداث:**
- **التكرار:** الخادم يتجاهل الحدث المكرر بنفس `eventId` خلال 60 ثانية. في التطبيق أيضًا، تجاهل أي `eventId` رأيته.
- **محتوى `data`:** يختلف حسب الحدث. **غير مؤكد** شكله الكامل لكل نوع. للتحقق: استدعاءات `RealtimeEventService.publish*`.
- **الاستخدام الصحيح:** استخدم الحدث كإشارة لإعادة جلب الكيان عبر REST، ولا تعتمد على `data` كمصدر للحقيقة.

### 4. إعادة الاتصال

- WebSocket **لا يحفظ الرسائل الفائتة**.
- بعد كل اتصال أو إعادة اتصال، أعد جلب: الطلبات الحالية، وعدد الإشعارات غير المقروءة، وتفاصيل الشاشة المفتوحة، ورسائل الدردشة المفتوحة.

## الجزء الثالث: الدردشة

### 1. الغرف والصلاحيات (`ChatAccessPolicy`)

| نوع الغرفة | من يدخل |
|---|---|
| غرفة تذكرة (تُنشأ مع التذكرة) | عميل الطلب، والفني الذي أنشأ التذكرة، وموظف الدعم المسند |
| غرفة مباشرة | طرفاها. تُنشأ بـ `POST /api/v1/chat/direct/{employeeId}` |
| الأدمن | يرى كل الغرف |

### 2. REST (لاحظ البادئة `/api/v1/chat`، بدون `tears`)

| العملية | Endpoint | ملاحظة |
|---|---|---|
| غرفي | `GET /api/v1/chat/my-rooms` | `ApiResponse` |
| الغرفة | `GET /api/v1/chat/{roomId}/room` | — |
| الرسائل | `GET /api/v1/chat/{roomId}/messages?page=0&size=30` | **غير مؤكد:** اتجاه الترتيب (الأحدث أولًا؟). للتحقق: `ChatService.getMessages` |
| إرسال (بديل REST) | `POST /api/v1/chat/send` | الجسم `SendMessageDto` |
| رفع ملف | `POST /api/v1/chat/upload` | multipart. يعيد رابطًا عامًا. ⚠️ **بلا فحص نوع**، والملف متاح للجميع عبر `/uploads/chat/...` |
| تعليم كمقروء | `PUT /api/v1/chat/{roomId}/read` | — |
| المتصلون | `GET /api/v1/chat/{roomId}/online` | — |

### 3. STOMP

| الإرسال إلى | الجسم | النتيجة |
|---|---|---|
| `/app/chat.send` | `SendMessageDto`: `{roomId*, type* (TEXT/IMAGE/FILE/VOICE/SYSTEM), message, fileUrl, fileName, fileSize, voiceDuration}` | الرسالة تُبث على `/topic/chat/{roomId}`، ويصل إشعار `CHAT_MESSAGE_RECEIVED` للطرف الآخر |
| `/app/chat.typing` | `{"roomId": 7, "typing": true}` | `/topic/chat/{roomId}/typing` |
| `/app/chat.delete` | `{"messageId": 55}` | `/topic/chat/{roomId}/delete` |

**قيود الإرسال:**
- الحد الأقصى للنص **4000 حرف**.
- للصور والملفات: ارفع أولًا عبر `/api/v1/chat/upload`، ثم أرسل `fileUrl`.

**مثال إرسال:**

```
SEND
destination:/app/chat.send
content-type:application/json

{"roomId":7,"type":"TEXT","message":"مرحبا، متى تجهز السيارة؟"}
^@
```

**الرسالة المستلمة (`ChatMessageResponse`):**

```json
{ "id": 301, "senderId": 12, "senderName": "اسم تجريبي", "type": "TEXT", "message": "مرحبا، متى تجهز السيارة؟",
  "fileUrl": null, "fileName": null, "fileSize": null, "mine": false, "voiceDuration": null,
  "deleted": false, "createdAt": "2026-12-13T10:00:00", "status": "SENT" }
```

**ملاحظات على الرسالة المستلمة:**
- `mine` يُحسب **بالنسبة للمرسل** عند البث (`ChatService.mapToResponse(message, sender)`)، فيصل `true` لكل المشتركين. قارن `senderId` بـ `userId` الخاص بك بدل الاعتماد على `mine`.
- **حالة الرسالة:** `status` يأخذ القيم `SENT`، `DELIVERED`، `READ`.

**الأخطاء** تصل إلى `/user/queue/errors`:

```json
{ "type": "ERROR", "success": false, "message": "<رسالة الخطأ>", "messageKey": "...", "messageAr": "...", "messageEn": "..." }
```
