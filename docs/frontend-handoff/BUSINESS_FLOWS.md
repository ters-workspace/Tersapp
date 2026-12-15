# دورة حياة الطلب والحالات والانتقالات

> **المصادر:**
> - `Service/RequestWorkflowService.java`: `updateStatus`، `validateStatusTransition`، `mapCustomerStatus`، `markVehicleReceived`
> - `PartsService`، `PricingAssignmentService`، `RequestPricingService`، `RepairReportService`، `RepairFlowService`، `PartApprovalService`، `RequestApprovalService`
> - `CarServiceRequestService` (الإلغاء)، `WarrantyService`، `TicketService`

## 1. ثلاث حالات لكل طلب (لا تخلط بينها)

يحمل كل طلب `CarServiceRequest` أكثر من حقل حالة:

| الحقل | الـ Enum | لمن | القيم |
|---|---|---|---|
| `staffStatus` | `StaffRequestStatus` | **مصدر الحقيقة** لسير العمل (الموظفون) | `NEW`، `RECEIVED`، `INSPECTION_IN_PROGRESS`، `TESTING`، `PARTS_REGISTERING`، `PRICING`، `REPORT_WRITING`، `PURCHASING`، `REPAIRING`، `DELIVERY_IN_PROGRESS`، `DELIVERED` |
| `customerStatus` | `CustomerRequestStatus` | ما يُعرض للعميل؛ مشتق من `staffStatus` | `PAYMENT_PENDING`، `REQUEST_CREATED`، `CAR_RECEIVED`، `CAR_INSPECTION`، `WAITING_APPROVAL`، `UNDER_REPAIR`، `READY_FOR_DELIVERY`، `DELIVERED`، `CANCELED` |
| `pricingStatus` | `PricingStatus` | مهمة موظف التسعير | `NEW`، `PRICING`، `PRICED`، `PURCHASING`، `DUNE` (تعني «تم» كما كُتبت في الكود) |
| `stage` | `WorkflowStage` | مرحلة عامة؛ تُضبط عند الإلغاء والتسليم | `NEW_REQUEST`… `DELIVERED`، `CANCELLED` |
| `RequestState` (في الـ DTOs) | `RequestState` | تصنيف مختصر للقوائم | `ACTIVE`، `COMPLETED`، `CANCELLED` |

**ملاحظات على الحالات:**
- **غير مستخدمة:** `PAYMENT_PENDING` لا تُضبط في أي مكان من الكود، فالطلب يُنشأ بعد نجاح الدفع فقط. لا تبنِ عليها منطقًا.
- **اختلاف التهجئة:** `CANCELED` (حالة العميل) تختلف عن `CANCELLED` (`WorkflowStage` و`RequestState`)، فاستخدم كلًّا في مكانه.

## 2. التسلسل الفعلي (يختلف قليلًا عن «المعتمد سابقًا»)

```mermaid
stateDiagram-v2
    [*] --> NEW: نجاح الدفعة الأولى (Moyasar / محفظة / كوبون 100%)
    NEW --> RECEIVED: الفني يرفع ≥ 5 صور استلام (تلقائي) أو receive/complete
    RECEIVED --> INSPECTION_IN_PROGRESS: الفني (يتطلب 5 صور محفوظة)
    INSPECTION_IN_PROGRESS --> PARTS_REGISTERING: الفني (add-parts أو تغيير الحالة)
    PARTS_REGISTERING --> PRICING: الفني send-to-pricing (إجراء خاص)
    PRICING --> REPORT_WRITING: موظف التسعير finish-pricing (إجراء خاص)
    REPORT_WRITING --> PURCHASING: الفني purchase/send بعد دفع القطع (إجراء خاص)
    REPORT_WRITING --> REPAIRING: الفني، إن لم توجد قطع تحتاج شراء وكل القطع مقرّرة والمعتمدة مدفوعة
    PURCHASING --> REPAIRING: الفني بعد complete purchase بفاتورة شراء
    REPAIRING --> TESTING: الفني (يتطلب فاتورة إصلاح لدورة الإصلاح الحالية)
    REPAIRING --> PARTS_REGISTERING: الفني (قطع جديدة اكتُشفت = دورة تسعير جديدة)
    TESTING --> INSPECTION_IN_PROGRESS: الفني (فشل الاختبار = دورة فحص جديدة TEST_FAILED)
    TESTING --> DELIVERY_IN_PROGRESS: الفني
    DELIVERY_IN_PROGRESS --> DELIVERED: الفني (يتطلب أن يحدد العميل موعد/طريقة التسليم)
    DELIVERED --> [*]
    NEW --> CANCELED: العميل (قبل استلام السيارة) + استرداد للمحفظة
```

**مقارنة بالتسلسل المعتمد سابقًا** (`NEW → RECEIVED → INSPECTION_IN_PROGRESS`): هذا الجزء مطبّق كما هو. الاختلافات بعده:

| الاختلاف | التفصيل |
|---|---|
| إرفاق التقرير ليس حالة مستقلة | يحدث داخل `REPORT_WRITING`. موافقة العميل ليست حالة موظف؛ العميل يرى `WAITING_APPROVAL` بعد إرسال التقرير |
| `PURCHASING` مرحلة إضافية | تقع بين التقرير والإصلاح عند الحاجة لشراء قطع |
| `TESTING` يمكن أن ترجع | ترجع إلى `INSPECTION_IN_PROGRESS` عند فشل الاختبار |
| `REPAIRING` يمكن أن ترجع | ترجع إلى `PARTS_REGISTERING` عند اكتشاف قطع جديدة |
| الضمان ليس حالة طلب | له كيان مستقل `WarrantyRequest`، بحالاته الخاصة (القسم 6) |
| الإلغاء ليس حالة موظف | يغيّر `customerStatus` إلى `CANCELED`، و`stage` إلى `CANCELLED` |

## 3. جدول الانتقالات (State Transition Table)

`PUT /api/v1/tears/employee/requests/{id}/status` بالجسم `{"status":"<StaffRequestStatus>","note":"اختياري"}`. **المستدعي يجب أن يكون الفني المسند للطلب** (`assignedTechnician`)، وإلا يعود الرد بخطأ `غير مصرح لك` (400). الحالتان `PRICING` و`PURCHASING` مرفوضتان هنا لأن لهما إجراءات خاصة.

| من | إلى | من ينفّذ | الـ Endpoint | الشروط | حالة العميل بعدها | الأحداث |
|---|---|---|---|---|---|---|
| — | `NEW` | النظام | تأكيد الدفعة الأولى (انظر PAYMENTS) | دفعة ناجحة | `REQUEST_CREATED` | إشعار `REQUEST_CREATED` للعميل؛ إشعار الأدمن بطلب جديد؛ WS `/topic/current-orders/{userId}`، `/topic/availability`، `/topic/events/{userId}` (`REQUEST_CREATED`) |
| `NEW` | `NEW` (إسناد) | ADMIN | `POST /admin/assignments/{requestId}/{employeeId}` أو `PUT .../technician` | دور الموظف يطابق المهمة | — | إشعار `PROVIDER_ASSIGNED` للعميل؛ إشعار `REQUEST_ASSIGNED` للموظف؛ حدث `TECHNICIAN_ASSIGNED` |
| `NEW` | `RECEIVED` | الفني المسند | `POST /employee/requests/{id}/receive` (multipart `images`) أو `receive/images` ثم `receive/complete`، أو `status=RECEIVED` | ≥ 5 صور استلام محفوظة (حد أقصى = 5 + إضافية) | `CAR_RECEIVED` | إشعار `REQUEST_IN_PREPARATION`؛ WS للطلب |
| `RECEIVED` | `INSPECTION_IN_PROGRESS` | الفني | `PUT .../status` | الاستلام مكتمل (5 صور) | `CAR_INSPECTION` | بدء دورة فحص `INITIAL`؛ إشعار `REQUEST_STATUS_CHANGED`؛ حدث `REQUEST_STATUS_CHANGED` |
| `INSPECTION_IN_PROGRESS` | `PARTS_REGISTERING` | الفني | `POST .../add-parts` (ينقل تلقائيًا) أو `PUT .../status` | — | `CAR_INSPECTION` | سجل تغييرات القطع |
| `PARTS_REGISTERING` | `PRICING` | الفني | `POST .../send-to-pricing` | قطع مسجّلة؛ موظف تسعير مختار (`assign-pricing-employee`) أو الأقل انشغالًا | `CAR_INSPECTION` | دورة تسعير جديدة؛ `pricingStatus=NEW`؛ إشعار `REQUEST_ASSIGNED` لموظف التسعير؛ WS `/topic/pricing-requests/{userId}` |
| (داخل `PRICING`) | — | موظف التسعير | `PUT /pricing/requests/{id}/start` ثم `PUT .../prising` | — | — | `pricingStatus=PRICING` |
| `PRICING` | `REPORT_WRITING` | موظف التسعير | `PUT /pricing/requests/{id}/finish-pricing` | كل القطع مسعّرة | `CAR_INSPECTION` (حتى يُرسل التقرير) | `pricingStatus=PRICED`؛ إشعار للفني |
| (داخل `REPORT_WRITING`) | — | الفني | `POST .../reports` ثم `POST .../reports/send` (أو الأدمن `POST /admin/requests/{id}/reports/send`) | — | `WAITING_APPROVAL` | إشعار `EXTRA_COST_APPROVAL` («نحتاج موافقتك»)؛ WS `/topic/report/{requestId}` |
| (داخل `REPORT_WRITING`) | — | العميل | `PUT /customer/requests/{rid}/reports/{repId}/parts/{partId}/decision` أو `.../parts/decisions`، ثم الدفع | — | `WAITING_APPROVAL` | إشعار `OFFER_APPROVED`؛ دفع القطع (PAYMENTS) |
| `REPORT_WRITING` | `PURCHASING` | الفني | `POST .../purchase/send` | قطع معتمدة ومدفوعة تحتاج شراء | `UNDER_REPAIR` | `pricingStatus=PURCHASING`؛ مهمة شراء؛ إشعار لموظف التسعير |
| `REPORT_WRITING` | `REPAIRING` | الفني | `PUT .../status` | كل القطع مقرّرة، والمعتمدة كلها مدفوعة، وقطعة مدفوعة واحدة على الأقل، ولا قطع تنتظر الشراء | `UNDER_REPAIR` | دورة إصلاح؛ إشعار `SERVICE_STARTED` |
| `PURCHASING` | `REPAIRING` | الفني | `PUT .../status` | موظف التسعير رفع فاتورة شراء ونفّذ `purchase/complete` | `UNDER_REPAIR` | دورة إصلاح؛ إشعار `SERVICE_STARTED` |
| `REPAIRING` | `TESTING` | الفني | `PUT .../status` | فاتورة إصلاح مرفوعة لدورة الإصلاح الحالية (`POST .../repair-invoices`) | `CAR_INSPECTION` | إنهاء دورة الإصلاح (`MOVED_TO_TESTING`) |
| `REPAIRING` | `PARTS_REGISTERING` | الفني | `PUT .../status` | — | `CAR_INSPECTION` | إنهاء دورة الإصلاح (`NEW_PARTS`)؛ دورة تسعير لاحقة |
| `TESTING` | `INSPECTION_IN_PROGRESS` | الفني | `PUT .../status` | — | `CAR_INSPECTION` | دورة فحص `TEST_FAILED` |
| `TESTING` | `DELIVERY_IN_PROGRESS` | الفني | `PUT .../status` | — | `READY_FOR_DELIVERY` | إشعار «السيارة جاهزة للتسليم» (`READY_FOR_DELIVERY:{id}`)؛ `pricingStatus=DUNE` إن كان `PRICED` |
| `DELIVERY_IN_PROGRESS` | `DELIVERED` | الفني | `PUT .../status` | العميل حدد التسليم (`PUT /customer/requests/{id}/delivery`) | `DELIVERED` | إشعار `SERVICE_COMPLETED`؛ WS `/topic/past-orders/{userId}`؛ يبدأ الضمان 30 يومًا |
| أي حالة | أي حالة | ADMIN | `PUT /admin/requests/{id}/status-override` (`AdminRequestStatusOverrideDto`) | تجاوز إداري بسبب؛ يُسجَّل في السجل | تُشتق من الحالة | إشعار `REQUEST_STATUS_CHANGED`؛ WS |
| `NEW` (قبل الاستلام) | `CANCELED` | العميل | `POST /service-request/cancel/{requestId}` (`CancelRequestDto`) | `customerStatus` ليس `CAR_RECEIVED` أو ما بعدها؛ غير مسترد سابقًا؛ سبب إلزامي (`CancelReason`)، و`otherReason` إلزامي مع `OTHER` | `CANCELED` | استرداد **100% للمحفظة** (`REFUND-{orderNumber}`)، أو إغلاق بمبلغ 0 إن كانت الدفعة بكوبون 100%؛ إشعار `REQUEST_CANCELLED` و`REFUND_COMPLETED`؛ WS `/topic/past-orders/{userId}`، `/topic/availability` |

**أحداث تصاحب كل تغيير حالة فعلي** (`RequestWorkflowService.updateStatus`):
- **سجل:** في `request_status_history`، مع ملاحظة الموظف إن وُجدت.
- **قنوات WebSocket:**
  - `/topic/current-orders/{customerUserId}` (`CurrentRequestDto`)
  - `/topic/request/{requestId}` (تفاصيل العميل)
  - `/topic/employee-requests/{technicianUserId}`
  - `/topic/employee-request-details/{requestId}`
  - `/topic/events/{customerUserId}` و`/topic/admin/events` (حدث `REQUEST_STATUS_CHANGED`)
- **إشعار للعميل:** `REQUEST_STATUS_CHANGED`، ما عدا الحالات التي لها إشعار خاص: `REPAIRING` و`DELIVERY_IN_PROGRESS` و`DELIVERED`.

## 4. ما يراه العميل وما يراه الموظف

| حالة الموظف | العميل يرى (`customerStatus`) | نص مقترح للعميل | بيانات متاحة للعميل | بيانات متاحة للموظف |
|---|---|---|---|---|
| `NEW` | `REQUEST_CREATED` | تم إنشاء الطلب | تفاصيل الطلب، الموعد، الموقع، المبلغ المدفوع | تفاصيل العميل والسيارة والموعد |
| `RECEIVED` | `CAR_RECEIVED` | تم استلام السيارة | صور الاستلام (`GET /service-request/{id}/received-image`) | صور الاستلام وملاحظة الاستلام |
| `INSPECTION_IN_PROGRESS`، `PARTS_REGISTERING`، `PRICING`، `TESTING` | `CAR_INSPECTION` | جاري الفحص | الخط الزمني | القطع، الدورات، التسعير |
| `REPORT_WRITING` (بعد إرسال التقرير) | `WAITING_APPROVAL` | بانتظار موافقتك | التقرير والقطع والأسعار وقراراته (`/customer/requests/{id}/approval`) | حالة قرار ودفع كل قطعة (`parts/payment-status`) |
| `PURCHASING`، `REPAIRING` | `UNDER_REPAIR` | جاري الإصلاح | — | مهمة الشراء، دورات الإصلاح، الفواتير |
| `DELIVERY_IN_PROGRESS` | `READY_FOR_DELIVERY` | جاهزة للتسليم | اختيار موعد التسليم | — |
| `DELIVERED` | `DELIVERED` | تم التسليم | التقييم، طلب الضمان (30 يومًا) | — |

## 5. التقرير وموافقة العميل لكل قطعة

1. **إصدارات التقرير:** كل إرسال للعميل ينشئ إصدارًا (`RequestReport`)، و`latest=true` للإصدار الحالي.
   - أنواع الإصدار (`ReportVersionType`): `PRICING`، `CUSTOMER_MODIFICATION`.
2. **جلب التقرير:**
   - `GET /customer/requests/{requestId}/approval` يعيد `PartApprovalReportDto` (القطع، السعر، القرار، حالة الدفع).
   - `GET .../approval/summary` يعيد `PartApprovalSummaryDto`.
3. **القرار لكل قطعة:** `PartDecision` بالقيم `APPROVED` و`REJECTED`، عبر:
   - `PUT .../reports/{reportId}/parts/{partId}/decision` بالجسم `{"decision":"APPROVED","note":"..."}`
   - أو `PUT .../reports/{reportId}/parts/decisions` بالجسم `{"decisions":[{"partId":1,"decision":"APPROVED"}]}`
4. **رفض الباقي:** `PUT .../reject` بالجسم `{"customerNote":"..."}` يرفض القطع **غير المقرّرة** فقط، ويُشعر الفني.
5. **طلب تعديل:** `PUT .../modify` بالجسم `{"parts":[{"partId":1,"quantity":2,...}]}` يسجّل طلب تعديل الكميات للفني. العميل لا ينشئ أسعارًا.
6. **دفع القطع المعتمدة غير المدفوعة:**
   - كل قطعة تدفع مرة واحدة: `PartPaymentStatus` بالقيم `UNPAID` و`PAYMENT_IN_PROGRESS` و`PAID`.
   - حالة القرار على مستوى التقرير (`ReportDecisionStatus`): `AWAITING_DECISION`، `PARTIALLY_DECIDED`، `ALL_APPROVED`، `ALL_REJECTED`، `MIXED`.
7. **التسليم:** `PUT .../delivery` بالجسم `{"locationId":1,"deliveryDate":"2026-12-20","deliveryTime":"16:00:00"}`.
   - **نفس الـ Endpoint** يُستخدم لتحديد بيانات استلام سيارة الضمان عندما يكون الضمان `APPROVED`.

## 6. الضمان (Warranty)

| الخطوة | من | Endpoint | الحالة (`WarrantyStatus` / `WarrantyCustomerStatus`) |
|---|---|---|---|
| طلب ضمان خلال **30 يومًا** من `deliveredAt` | العميل | `POST /customer/requests/{requestId}/warranty`، multipart: `dto` نص JSON `{"warrantyReason":"PREVIOUS_PROBLEM_RETURNED","description":"..."}` + `images` | `PENDING_REVIEW` / `SUBMITTED` |
| قبول | SUPPORT أو ADMIN | `PUT /ticket/warranty/{id}/approve` | `APPROVED` / `WAITING_FOR_PICKUP_INFO`؛ `warrantyEligibility=COVERED` |
| رفض | SUPPORT أو ADMIN | `PUT /ticket/warranty/{id}/reject` بالجسم `{"reason":"..."}` | `REJECTED` / `REJECTED` |
| بيانات الاستلام | العميل | `PUT /customer/requests/{requestId}/delivery` | — |
| استلام السيارة | الفني | `POST /employee/requests/warranty/{warrantyId}/receive` (images) | `INSPECTION` / `VEHICLE_RECEIVED` |
| التقدم | الفني | `PATCH /employee/requests/warranty/{warrantyId}/status?status=` | `INSPECTION → REPAIRING → TESTING → DELIVERY_IN_PROGRESS → DELIVERED` فقط بهذا الترتيب |

**مرجع القيم:**
- `WarrantyReason`: `PREVIOUS_PROBLEM_RETURNED`، `REPAIRED_PART_PROBLEM`، `ELECTRONIC_INSPECTION_SERVICE`، `OTHER_RELATED_TO_PREVIOUS_REPAIR`.
- `WarrantyEligibilityStatus`: `PENDING_REVIEW`، `NOT_COVERED`، `COVERED`.

**قنوات WebSocket:** `/topic/warranty/{userId}`، `/topic/warranty-details/{warrantyId}`، `/topic/employee-warranty-details/{warrantyId}`.

> **غير مؤكد:** القيم `REQUEST_SENT` و`RECEIVED` موجودة في `WarrantyStatus`. `RECEIVED` تُضبط في مسار واحد (`RequestWorkflowService:1025`)، ولم أتتبع كل استخداماته. للتحقق: تشغيل سيناريو ضمان كامل.

## 7. التذاكر والدعم

| البند | التفاصيل |
|---|---|
| من ينشئ التذكرة | **الفني فقط** (`EmployeeRole.TECHNICIAN`) عبر `POST /api/v1/tears/ticket/creat`. **العميل لا ينشئ تذاكر**؛ يتواصل عبر الضمان أو الدردشة |
| جسم الإنشاء | `CreateTicketDto`: `requestId`، `problemType` (`TicketProblemType`)، `priority` (`URGENT`/`IMPORTANT`/`NOT_URGENT`)، `description` (≤ 1000)، واختياريًا: `reportId`، `partId`، `targetStage` (`StaffRequestStatus`)، `rollbackReason` |
| ما يحدث عند الإنشاء | تُنشأ غرفة دردشة للتذكرة، ويُشعر الدعم والإدارة |
| حالات التذكرة (`TicketStatus`) | `ACTIVE` ← `IN_PROGRESS` ← `SOLVED`، عبر `PUT /ticket/update/{ticketId}/status` (SUPPORT) أو `PUT /admin/tickets/{ticketId}/status` (ADMIN) |
| أنواع المشكلة الإضافية للدعم | `CUSTOMER_REAPPROVAL`، `CUSTOMER_UNREACHABLE`، `STAGE_ROLLBACK`، `PARTS_REPRICING` |

## 8. الإسناد وتغيير المسؤول (الإدارة)

| العملية | المسار | ملاحظة |
|---|---|---|
| إسناد طلب لموظف | `POST /api/v1/tears/admin/assignments/{requestId}/{employeeId}` | **المعتمد**. دور الموظف يحدد نوع الإسناد (فني/تسعير/دعم) |
| إسناد (مسار بديل) | `POST /api/v1/tears/dashboard/assign?requestId=&employeeId=` و`POST /api/v1/tears/dashboard/admin/assign?...` | مساران قديمان مكرران |
| تغيير الفني | `PUT /api/v1/tears/admin/assignments/{requestId}/technician` بالجسم `AdminEmployeeAssignmentDto` | يُشعر الموظف الجديد |
| تغيير موظف التسعير | `PUT /api/v1/tears/admin/assignments/{requestId}/pricing-employee` | — |
| الطلبات غير المسندة | `GET /api/v1/tears/dashboard/requests/unassigned` | — |
| طلبات موظف | `GET /api/v1/tears/dashboard/employees/{employeeId}/assigned-requests` و`/completed-requests` | — |

**دورة الإسناد** (`AssignmentRole`: `ENGINEER`، `PRICING`، `SUPPORT`؛ `AssignmentStatus`: `ACTIVE`، `COMPLETED`، `CANCELLED`) تُحفظ في سجل الإسناد.

## 9. المواعيد

| البند | التفاصيل |
|---|---|
| الأوقات الثابتة | 08:00، 09:00، 10:00، 11:00، 12:00، 16:00، 17:00، 18:00، 19:00 (`AppointmentService`) |
| حالة كل موعد (`AppointmentSlotStatus`) | `AVAILABLE`، `BOOKED`، `PENDING`. **غير مؤكد:** معنى `PENDING` بالضبط، ويبدو أنه حجز بانتظار الدفع. للتحقق: `AppointmentService` السطور 106–135 |
| المواعيد المتاحة ليوم | `GET /api/v1/tears/service-request/availability?date=2026-12-20`، مسار عام |
| كل المواعيد | `GET .../availability/all` |
| التحديث اللحظي | قناة `/topic/availability`. تنبيه: تُرسل قائمة كاملة جديدة عند الإنشاء والإلغاء |

## 10. التقييم

`POST /api/v1/tears/service-request/review/{requestId}` بالجسم `{"rating":5,"comment":"..."}` بعد التسليم.

**غير مؤكد:** مدى قيمة `rating` وشرط الحالة. للتحقق: `CarServiceRequestService.addReview`.
