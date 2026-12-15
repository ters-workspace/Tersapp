# مرجع DTOs و Enums – Tears Backend

> مولَّد من الكود الفعلي بتاريخ 2026-12-13 (الحزم `DTO` و `InpDTO` و `OutDTO`، وكيانات `Model` التي تُعاد مباشرة من الـ API). أمثلة JSON مبنية من أنواع الحقول (قيم توضيحية وليست بيانات حقيقية).

## قواعد عامة

- كل Enum يُرسل **نصًا** بالاسم الإنجليزي كما في الجدول (حساس لحالة الأحرف). النص العربي المعروض للمستخدم ليس قيمة API.
- **مطلوب** = عليه `@NotNull/@NotBlank/@NotEmpty`. هذه القيود لا تُطبَّق إلا إن كان الـ Endpoint يستخدم `@Valid` (مذكور في API_REFERENCE). الحقول بدون قيد قد تكون مطلوبة منطقيًا داخل الخدمة.
- حقول `@JsonIgnore` لا تظهر في JSON وحُذفت من الأمثلة.
- `null` في الأمثلة = نوع غير معروف أو علاقة كيان.

## Enums (64)

| Enum | القيم الفعلية (تُرسل نصًا) | الملف |
|---|---|---|
| `AppointmentSlotStatus` | AVAILABLE, BOOKED, PENDING | `Enums/AppointmentSlotStatus.java` |
| `AppStatus` | READY, CRASHED, CLOSED | `Enums/AppStatus.java` |
| `AssignmentRole` | ENGINEER, PRICING, SUPPORT | `Enums/AssignmentRole.java` |
| `AssignmentStatus` | ACTIVE, COMPLETED, CANCELLED | `Enums/AssignmentStatus.java` |
| `CancelReason` | PRICE_NOT_SUITABLE, SUPPORT_NOT_RESPONDING, REQUEST_DELAYED, CHANGED_MY_MIND, OTHER | `Enums/CancelReason.java` |
| `ChatStatus` | OPEN, CLOSED | `Enums/ChatStatus.java` |
| `CouponBalanceTxType` | EARNED, TRANSFERRED_TO_WALLET, WITHDRAWAL_REQUESTED, WITHDRAWAL_RETURNED | `Enums/CouponBalanceTxType.java` |
| `CouponCustomerType` | ALL_CUSTOMERS, NEW_CUSTOMERS, EXISTING_CUSTOMERS | `Enums/CouponCustomerType.java` |
| `CouponRewardType` | FIXED, PERCENTAGE | `Enums/CouponRewardType.java` |
| `CouponStage` | SERVICE, REPORT, BOTH | `Enums/CouponStage.java` |
| `CouponType` | GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL | `Enums/CouponType.java` |
| `CouponWithdrawalStatus` | PENDING, PAID, REJECTED | `Enums/CouponWithdrawalStatus.java` |
| `CustomerReportFilter` | ALL, PENDING, APPROVED, REJECTED | `Enums/CustomerReportFilter.java` |
| `CustomerReportStatus` | PENDING, APPROVED, REJECTED, UNKNOWN | `Enums/CustomerReportStatus.java` |
| `CustomerRequestStatus` | PAYMENT_PENDING, REQUEST_CREATED, CAR_RECEIVED, CAR_INSPECTION, WAITING_APPROVAL, UNDER_REPAIR, READY_FOR_DELIVERY, DELIVERED, CANCELED | `Enums/CustomerRequestStatus.java` |
| `DashboardSection` | ALL, CUSTOMER, EMPLOYEE, SUPPORT, WARRANTY | `Enums/DashboardSection.java` |
| `EmployeeCity` | MAKKAH, JEDDAH | `Enums/EmployeeCity.java` |
| `EmployeeRole` | TECHNICIAN, PRICING, SUPPORT, ADMIN | `Enums/EmployeeRole.java` |
| `InspectionCycleTrigger` | INITIAL, TEST_FAILED | `Enums/InspectionCycleTrigger.java` |
| `InvoiceType` | PURCHASE, REPAIR | `Enums/InvoiceType.java` |
| `JobTitle` | TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN | `Enums/JobTitle.java` |
| `LegacyPaymentSource` | LEGACY_INTENT, LEGACY_WALLET | `Enums/LegacyPaymentSource.java` |
| `MessageType` | TEXT, IMAGE, FILE, VOICE, SYSTEM | `Enums/MessageType.java` |
| `NotificationActionType` | NONE, OPEN_ENTITY, OPEN_SECTION, OPEN_APP_LINK | `Enums/NotificationActionType.java` |
| `NotificationCategory` | REQUEST, QUOTATION, PAYMENT, APPOINTMENT, SERVICE, CHAT, COUPON, SUPPORT, WARRANTY, SYSTEM, ACCOUNT | `Enums/NotificationCategory.java` |
| `NotificationEntityType` | REQUEST, REQUEST_REPORT, QUOTATION, PAYMENT, APPOINTMENT, SERVICE, CHAT, COUPON, WARRANTY, SUPPORT_TICKET | `Enums/NotificationEntityType.java` |
| `NotificationPriority` | LOW, NORMAL, HIGH, CRITICAL | `Enums/NotificationPriority.java` |
| `NotificationSection` | HOME, NOTIFICATIONS, REQUESTS, COUPONS, PROFILE, WARRANTY, SUPPORT, CHAT | `Enums/NotificationSection.java` |
| `NotificationTemplate` | CAR_ADDED(NotificationType.CAR_ADDED, NotificationCategory.ACCOUNT, NotificationSection.PROFILE, "🚘 كذا تمام يا {firstName | `Enums/NotificationTemplate.java` |
| `NotificationType` | REQUEST_CREATED, REQUEST_CANCELLED, REQUEST_STATUS_CHANGED, REQUEST_ASSIGNED, REQUEST_DELIVERED, QUOTATION_CREATED, QUOTATION_SENT, QUOTATION_UPDATED, PAYMENT_REQUIRED, PAYMENT_SUCCEEDED, PAYMENT_FAILED, APPOINTMENT_CONFIRMED, APPOINTMENT_RESCHEDULED, APPOINTMENT_CANCELLED, REPORT_ATTACHED, CAR_RESEIVE_ATTACHED, SERVICE_STARTED, SERVICE_COMPLETED, CHAT_MESSAGE_RECEIVED, COUPON_AVAILABLE, COUPON_EXPIRING, COUPON_APPLIED, CAR_ADDED, ACCOUNT_UPDATED, REFUND_COMPLETED, SUPPORT_TICKET_CREATED, SUPPORT_TICKET_ACCEPTED, SUPPORT_TICKET_SOLVED, WARRANTY_CREATED, WARRANTY_RECEIVING_CONFIRMED, WARRANTY_STATUS_UPDATED, WARRANTY_APPROVED, WARRANTY_RECEIVED, WARRANTY_REJECTED, SYSTEM_ANNOUNCEMENT | `Enums/NotificationType.java` |
| `PartChangeAction` | ADDED, UPDATED, DELETED, PRICED, APPROVED, REJECTED, PAID | `Enums/PartChangeAction.java` |
| `PartDecision` | APPROVED, REJECTED | `Enums/PartDecision.java` |
| `PartPaymentStatus` | UNPAID, PAYMENT_IN_PROGRESS, PAID | `Enums/PartPaymentStatus.java` |
| `PaymentIntentType` | REQUEST, FINAL_PAYMENT, WALLET_TOPUP | `Enums/PaymentIntentType.java` |
| `PaymentItemStatus` | PENDING, PAID, FAILED, EXPIRED, DUPLICATE | `Enums/PaymentItemStatus.java` |
| `PaymentMethod` | APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON | `Enums/PaymentMethod.java` |
| `PaymentStatus` | PENDING, INITIATED, PAID, EXPIRED, FAILED, REFUNDED | `Enums/PaymentStatus.java` |
| `PricingCycleStatus` | SENT, IN_PROGRESS, PRICED | `Enums/PricingCycleStatus.java` |
| `PricingStatus` | NEW, PRICING, PRICED, PURCHASING, DUNE | `Enums/PricingStatus.java` |
| `ReadStatus` | SENT, DELIVERED, READ | `Enums/ReadStatus.java` |
| `RefundMethod` | WALLET, ORIGINAL_PAYMENT_METHOD | `Enums/RefundMethod.java` |
| `RefundStatus` | NOT_REFUNDED, PROCESSING, REFUNDED, FAILED | `Enums/RefundStatus.java` |
| `RepairCycleEndReason` | MOVED_TO_TESTING, NEW_PARTS | `Enums/RepairCycleEndReason.java` |
| `ReportApprovalFilter` | ALL, PENDING, APPROVED, REJECTED | `Enums/ReportApprovalFilter.java` |
| `ReportDecisionStatus` | AWAITING_DECISION, PARTIALLY_DECIDED, ALL_APPROVED, ALL_REJECTED, MIXED | `Enums/ReportDecisionStatus.java` |
| `ReportStatus` | PENDING, APPROVED, REJECTED | `Enums/ReportStatus.java` |
| `ReportVersionType` | PRICING, CUSTOMER_MODIFICATION | `Enums/ReportVersionType.java` |
| `RequestNoteType` | CUSTOMER, EMPLOYEE, ADMIN | `Enums/RequestNoteType.java` |
| `RequestState` | ACTIVE, COMPLETED, CANCELLED | `Enums/RequestState.java` |
| `ServiceOption` | ALL("كل الخدمات", 0), FULL_MAINTENANCE("صيانة شاملة", 250), BODY_PAINT("سمكرة ودهان", 250), ELECTRONIC_CHECK("فحص إلكتروني", 150) | `Enums/ServiceOption.java` |
| `StaffRequestActionRule` | RECEIVED(true, false), INSPECTION(false, false), REPAIR(false, false), COMPLETED(false, false) | `Enums/StaffRequestActionRule.java` |
| `StaffRequestStatus` | NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED | `Enums/StaffRequestStatus.java` |
| `TicketPriority` | URGENT, IMPORTANT, NOT_URGENT | `Enums/TicketPriority.java` |
| `TicketProblemType` | UNCLEAR_DIAGNOSIS, MECHANICAL, ELECTRICAL, AC_COOLING, TIRES_BRAKES, PERIODIC_MAINTENANCE, BODY_DAMAGE, OTHER, CUSTOMER_REAPPROVAL, CUSTOMER_UNREACHABLE, STAGE_ROLLBACK, PARTS_REPRICING | `Enums/TicketProblemType.java` |
| `TicketStatus` | ACTIVE, IN_PROGRESS, SOLVED | `Enums/TicketStatus.java` |
| `TransactionType` | DEPOSIT, WITHDRAW, PAYMENT, REFUND | `Enums/TransactionType.java` |
| `UserRole` | ADMIN, EMPLOYEE, CUSTOMER | `Enums/UserRole.java` |
| `UserStatus` | PENDING_VERIFICATION, ACTIVE, INACTIVE | `Enums/UserStatus.java` |
| `WarrantyCustomerStatus` | SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED | `Enums/WarrantyCustomerStatus.java` |
| `WarrantyEligibilityStatus` | PENDING_REVIEW, NOT_COVERED, COVERED | `Enums/WarrantyEligibilityStatus.java` |
| `WarrantyImageType` | CUSTOMER_PROBLEM, CAR_RECEIVED | `Enums/WarrantyImageType.java` |
| `WarrantyReason` | PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR | `Enums/WarrantyReason.java` |
| `WarrantyStatus` | REQUEST_SENT, PENDING_REVIEW, APPROVED, REJECTED, RECEIVED, INSPECTION, REPAIRING, TESTING, DELIVERY_IN_PROGRESS, DELIVERED | `Enums/WarrantyStatus.java` |
| `WorkflowStage` | NEW_REQUEST, ASSIGNED, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, REPORT_WRITING, PARTS_REGISTERING, PRICING, WAITING_APPROVAL, REPAIRING, READY, DELIVERED, CANCELLED | `Enums/WorkflowStage.java` |

## DTOs (191)

الفهرس: [AddPartsDto](#addpartsdto) · [AdminCouponCustomerDto](#admincouponcustomerdto) · [AdminCreateEmployeeDTO](#admincreateemployeedto) · [AdminDeviceDto](#admindevicedto) · [AdminEmployeeAssignmentDto](#adminemployeeassignmentdto) · [AdminPartDto](#adminpartdto) · [AdminRequestStatusOverrideDto](#adminrequeststatusoverridedto) · [AdminTicketStatusDto](#adminticketstatusdto) · [AssignPricingEmployeeDto](#assignpricingemployeedto) · [AuthStatusDto](#authstatusdto) · [CalculateCouponRequest](#calculatecouponrequest) · [CancelRequestDto](#cancelrequestdto) · [ChangePasswordDTO](#changepassworddto) · [ChatMessageResponse](#chatmessageresponse) · [ChatRoomListDto](#chatroomlistdto) · [ChatRoomResponse](#chatroomresponse) · [CheckoutResponse](#checkoutresponse) · [ConfirmFinalMobilePaymentResponse](#confirmfinalmobilepaymentresponse) · [ConfirmMobilePaymentRequest](#confirmmobilepaymentrequest) · [ConfirmMobilePaymentResponse](#confirmmobilepaymentresponse) · [ContactInfoDto](#contactinfodto) · [Coupon](#coupon) · [CouponBalanceDto](#couponbalancedto) · [CouponBalanceTransactionDto](#couponbalancetransactiondto) · [CouponBalanceTransferRequest](#couponbalancetransferrequest) · [CouponCalculationResponse](#couponcalculationresponse) · [CouponListDto](#couponlistdto) · [CouponStatsDto](#couponstatsdto) · [CouponUsageReportDto](#couponusagereportdto) · [CouponWithdrawalCreateRequest](#couponwithdrawalcreaterequest) · [CouponWithdrawalDecisionRequest](#couponwithdrawaldecisionrequest) · [CouponWithdrawalDto](#couponwithdrawaldto) · [CreateCouponRequest](#createcouponrequest) · [CreatePaymentIntentRequest](#createpaymentintentrequest) · [CreatePaymentRequestDto](#createpaymentrequestdto) · [CreatePaymentSessionDto](#createpaymentsessiondto) · [CreateRequestStepDto](#createrequeststepdto) · [CreateTicketDto](#createticketdto) · [CurrentRequestDto](#currentrequestdto) · [CustomerAppStats](#customerappstats) · [CustomerApprovalHistoryDto](#customerapprovalhistorydto) · [CustomerCouponDto](#customercoupondto) · [CustomerModifyReportDto](#customermodifyreportdto) · [CustomerPartDto](#customerpartdto) · [CustomerRegisterDTO](#customerregisterdto) · [CustomerReportCardDto](#customerreportcarddto) · [CustomerReportListDto](#customerreportlistdto) · [CustomerReportPartDto](#customerreportpartdto) · [CustomerRequestTimelineItemDto](#customerrequesttimelineitemdto) · [CustomerServiceStats](#customerservicestats) · [CustomerWarrantyStatusHistoryDto](#customerwarrantystatushistorydto) · [DashboardContactResponseDto](#dashboardcontactresponsedto) · [DashboardDto](#dashboarddto) · [DashboardItemDto](#dashboarditemdto) · [DashboardStatsDto](#dashboardstatsdto) · [DashboardStatusCountDto](#dashboardstatuscountdto) · [DeleteMessageDto](#deletemessagedto) · [DeliveryRequestDto](#deliveryrequestdto) · [EmployeeAppStats](#employeeappstats) · [EmployeeAssignedRequestDto](#employeeassignedrequestdto) · [EmployeeCompletedRequestDto](#employeecompletedrequestdto) · [EmployeeDashboardDto](#employeedashboarddto) · [EmployeeListDto](#employeelistdto) · [EmployeeLoginInfo](#employeelogininfo) · [EmployeeRegisterDTO](#employeeregisterdto) · [EmployeeReportCardDto](#employeereportcarddto) · [EmployeeRequestActivityDto](#employeerequestactivitydto) · [EmployeeRequestDetailsDto](#employeerequestdetailsdto) · [EmployeeRequestResponseDto](#employeerequestresponsedto) · [EmployeeSupportListDto](#employeesupportlistdto) · [EmployeeWarrantyDetailsDto](#employeewarrantydetailsdto) · [EmployeeWarrantyStatusHistoryDto](#employeewarrantystatushistorydto) · [FinalMobilePaymentResponse](#finalmobilepaymentresponse) · [FinalPaymentCouponDto](#finalpaymentcoupondto) · [HourlyOrdersDto](#hourlyordersdto) · [InpCarDto](#inpcardto) · [InvoiceDto](#invoicedto) · [IstimaraData](#istimaradata) · [IstimaraResponse](#istimararesponse) · [LocationDto](#locationdto) · [LoginDTO](#logindto) · [LoginResponse](#loginresponse) · [MobilePaymentResponse](#mobilepaymentresponse) · [MonthlyStatisticsDto](#monthlystatisticsdto) · [NotificationActionDto](#notificationactiondto) · [NotificationDto](#notificationdto) · [NotificationListResponse](#notificationlistresponse) · [OutCarBrandDTO](#outcarbranddto) · [OutCarDetailsDTO](#outcardetailsdto) · [OutCarModelDTO](#outcarmodeldto) · [OutLocationDto](#outlocationdto) · [OutMyCarDTO](#outmycardto) · [OwnedCouponDto](#ownedcoupondto) · [PartApprovalItemDto](#partapprovalitemdto) · [PartApprovalReportDto](#partapprovalreportdto) · [PartApprovalSummaryDto](#partapprovalsummarydto) · [PartChangeDto](#partchangedto) · [PartDecisionHistoryDto](#partdecisionhistorydto) · [PartDecisionInputDto](#partdecisioninputdto) · [PartDecisionsInputDto](#partdecisionsinputdto) · [PartDetailsDto](#partdetailsdto) · [PartDto](#partdto) · [PartPaymentHistoryDto](#partpaymenthistorydto) · [PartPaymentHistoryDto.Item](#partpaymenthistorydtoitem) · [PartPaymentPreviewDto](#partpaymentpreviewdto) · [PartReportDto](#partreportdto) · [PartsDetailsDto](#partsdetailsdto) · [PartsSummaryDto](#partssummarydto) · [PaymentGatewaySetting](#paymentgatewaysetting) · [PaymentResponseDto](#paymentresponsedto) · [PaymentSummaryDto](#paymentsummarydto) · [PeriodDto](#perioddto) · [PhoneNumberDTO](#phonenumberdto) · [PreviewRequestDto](#previewrequestdto) · [PreviewResponseDto](#previewresponsedto) · [PricingCycleDto](#pricingcycledto) · [PricingDocumentDto](#pricingdocumentdto) · [PricingEmployeeOptionDto](#pricingemployeeoptiondto) · [PricingPartDto](#pricingpartdto) · [PricingRequestCardDto](#pricingrequestcarddto) · [PricingRequestDetailsDto](#pricingrequestdetailsdto) · [PricingRequestDto](#pricingrequestdto) · [PricingResponse](#pricingresponse) · [PricingTimelineDto](#pricingtimelinedto) · [PurchasePartDto](#purchasepartdto) · [PurchaseSendDto](#purchasesenddto) · [PurchaseTaskDto](#purchasetaskdto) · [Quality](#quality) · [ReceivedImageDto](#receivedimagedto) · [RefreshTokenRequestDto](#refreshtokenrequestdto) · [RegisterDeviceDto](#registerdevicedto) · [RejectReportDto](#rejectreportdto) · [RejectWarrantyDto](#rejectwarrantydto) · [RepairReportDto](#repairreportdto) · [ReportDto](#reportdto) · [ReportPreviewDto](#reportpreviewdto) · [ReportSnapshotPartDto](#reportsnapshotpartdto) · [RequestCyclesDto](#requestcyclesdto) · [RequestCyclesDto.InspectionCycleItem](#requestcyclesdtoinspectioncycleitem) · [RequestCyclesDto.PricingCycleItem](#requestcyclesdtopricingcycleitem) · [RequestCyclesDto.PurchaseTaskItem](#requestcyclesdtopurchasetaskitem) · [RequestCyclesDto.RepairCycleItem](#requestcyclesdtorepaircycleitem) · [RequestDetailsDto](#requestdetailsdto) · [RequestHistoryDto](#requesthistorydto) · [RequestImageDto](#requestimagedto) · [RequestNoteDTO](#requestnotedto) · [RequestNotificationSummaryDto](#requestnotificationsummarydto) · [RequestResponseDto](#requestresponsedto) · [RequestReviewDto](#requestreviewdto) · [RequestSummaryDto](#requestsummarydto) · [ResetAdminPasswordDto](#resetadminpassworddto) · [ResetPasswordDto](#resetpassworddto) · [SendMessageDto](#sendmessagedto) · [SendOtpDto](#sendotpdto) · [SlotDto](#slotdto) · [StatisticsDto](#statisticsdto) · [SupportEmployeeDto](#supportemployeedto) · [TechnicianPartStatusDto](#technicianpartstatusdto) · [TicketDetailsDto](#ticketdetailsdto) · [TicketListDto](#ticketlistdto) · [TicketResponseDto](#ticketresponsedto) · [TicketSupportCountDto](#ticketsupportcountdto) · [TimelineItemDto](#timelineitemdto) · [TokenResponseDto](#tokenresponsedto) · [TypingDto](#typingdto) · [UnregisterDeviceDto](#unregisterdevicedto) · [UpdateCouponRequest](#updatecouponrequest) · [UpdateEmployeeProfileDTO](#updateemployeeprofiledto) · [UpdatePartsDto](#updatepartsdto) · [UpdateProfileDTO](#updateprofiledto) · [UpdateRequestDto](#updaterequestdto) · [UpdateStatusDTO](#updatestatusdto) · [UpdateTicketStatusDto](#updateticketstatusdto) · [UploadResponse](#uploadresponse) · [UserProfileDto](#userprofiledto) · [ValidateCouponDto](#validatecoupondto) · [VehicleReceivingUploadResultDto](#vehiclereceivinguploadresultdto) · [VerifyChangePasswordDTO](#verifychangepassworddto) · [VerifyEmployeeOtpDTO](#verifyemployeeotpdto) · [VerifyOtpDTO](#verifyotpdto) · [VerifyOtpResponse](#verifyotpresponse) · [WalletResponseDto](#walletresponsedto) · [WalletTopupRequest](#wallettopuprequest) · [WalletTransactionResponseDto](#wallettransactionresponsedto) · [WarrantyDetailsDto](#warrantydetailsdto) · [WarrantyImageResponseDto](#warrantyimageresponsedto) · [WarrantyRequestDto](#warrantyrequestdto) · [WarrantyRequestSummaryDto](#warrantyrequestsummarydto) · [WarrantyResponseDto](#warrantyresponsedto) · [WorkingHoursResponseDto](#workinghoursresponsedto) · [previewDto](#previewdto)

### AddPartsDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `generalNote` | `String` |  |  |
| `parts` | `List<PartDto>` | @NotEmpty() @Valid |  |

```json
{
  "generalNote": "string",
  "parts": [
    {
      "name": "string",
      "type": "string",
      "quantity": 0,
      "laborCost": 0,
      "notes": "string",
      "finalPrice": 0
    }
  ]
}
```

### AdminCouponCustomerDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `customerId` | `Integer` |  |  |
| `fullName` | `String` |  |  |
| `phoneNumber` | `String` |  |  |

```json
{
  "customerId": 0,
  "fullName": "string",
  "phoneNumber": "string"
}
```

### AdminCreateEmployeeDTO

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fullName` | `String` |  |  |
| `fullNameAr` | `String` |  |  |
| `phoneNumber` | `String` |  |  |
| `jobTitle` | `JobTitle` (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN) |  |  |
| `city` | `EmployeeCity` (MAKKAH, JEDDAH) |  |  |
| `employeeRole` | `EmployeeRole` (TECHNICIAN, PRICING, SUPPORT, ADMIN) |  |  |

```json
{
  "fullName": "string",
  "fullNameAr": "string",
  "phoneNumber": "string",
  "jobTitle": "TECHNICIAN",
  "city": "MAKKAH",
  "employeeRole": "TECHNICIAN"
}
```

### AdminDeviceDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `userId` | `Integer` |  |  |
| `userName` | `String` |  |  |
| `userPhone` | `String` |  |  |
| `fcmToken` | `String` |  |  |
| `deviceType` | `String` |  |  |
| `active` | `Boolean` |  |  |
| `lastSeen` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "userId": 0,
  "userName": "string",
  "userPhone": "string",
  "fcmToken": "string",
  "deviceType": "string",
  "active": false,
  "lastSeen": "2026-12-31T10:00:00"
}
```

### AdminEmployeeAssignmentDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `employeeId` | `Integer` | @NotNull |  |
| `reason` | `String` | @NotBlank @Size(max = 1000) |  |

```json
{
  "employeeId": 0,
  "reason": "string"
}
```

### AdminPartDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `notes` | `String` |  |  |
| `finalPrice` | `Integer` |  | سعر الوحدة: يحدده موظف التسعير، ويستطيع موظف الصيانة تعديله أثناء مراجعة القطع بعد التسعير (حالة REPORT_WRITING) وقبل موافقة العميل. اختياري. |

```json
{}
```

### AdminRequestStatusOverrideDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `status` | `StaffRequestStatus` (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) | @NotNull |  |
| `reason` | `String` | @NotBlank @Size(max = 1000) |  |

```json
{
  "status": "NEW",
  "reason": "string"
}
```

### AdminTicketStatusDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `status` | `TicketStatus` (ACTIVE, IN_PROGRESS, SOLVED) | @NotNull() |  |
| `accepted` | `Boolean` |  | قرار الإدارة على تذكرة «الرجوع إلى مرحلة سابقة» عند إغلاقها (SOLVED): true قبول، false رفض. لا يُخزَّن في عمود جديد: يُضاف إلى وصف التذكرة ويُرسل في الإشعار. |
| `decisionNote` | `String` | @Size(max = 500) |  |

```json
{
  "status": "ACTIVE",
  "accepted": false,
  "decisionNote": "string"
}
```

### AssignPricingEmployeeDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `pricingEmployeeId` | `Integer` |  |  |

```json
{
  "pricingEmployeeId": 0
}
```

### AuthStatusDto

الحزمة: `OutDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `authenticated` | `boolean` |  |  |
| `userId` | `Integer` |  |  |
| `empId` | `Integer` |  |  |
| `custmId` | `Integer` |  |  |
| `name` | `String` |  |  |
| `role` | `String` |  |  |

```json
{
  "authenticated": false,
  "userId": 0,
  "empId": 0,
  "custmId": 0,
  "name": "string",
  "role": "string"
}
```

### CalculateCouponRequest

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `couponCode` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `hydraulicTruck` | `boolean` |  |  |

```json
{
  "couponCode": "string",
  "serviceOption": "string",
  "hydraulicTruck": false
}
```

### CancelRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `reason` | `CancelReason` (PRICE_NOT_SUITABLE, SUPPORT_NOT_RESPONDING, REQUEST_DELAYED, CHANGED_MY_MIND, OTHER) |  |  |
| `otherReason` | `String` |  |  |

```json
{
  "reason": "PRICE_NOT_SUITABLE",
  "otherReason": "string"
}
```

### ChangePasswordDTO

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `newPassword` | `String` |  |  |
| `confirmPassword` | `String` |  |  |

```json
{
  "newPassword": "string",
  "confirmPassword": "string"
}
```

### ChatMessageResponse

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `senderId` | `Integer` |  |  |
| `senderName` | `String` |  |  |
| `type` | `MessageType` (TEXT, IMAGE, FILE, VOICE, SYSTEM) |  |  |
| `message` | `String` |  |  |
| `fileUrl` | `String` |  |  |
| `fileName` | `String` |  |  |
| `fileSize` | `Long` |  |  |
| `mine` | `Boolean` |  |  |
| `voiceDuration` | `Integer` |  |  |
| `deleted` | `Boolean` |  | رسالة محذوفة: يظهر مكانها بدون محتوى |
| `createdAt` | `LocalDateTime` |  |  |
| `status` | `ReadStatus` (SENT, DELIVERED, READ) |  |  |

```json
{
  "id": 0,
  "senderId": 0,
  "senderName": "string",
  "type": "TEXT",
  "message": "string",
  "fileUrl": "string",
  "fileName": "string",
  "fileSize": 0,
  "mine": false,
  "voiceDuration": 0,
  "deleted": false,
  "createdAt": "2026-12-31T10:00:00",
  "status": "SENT"
}
```

### ChatRoomListDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `roomId` | `Integer` |  |  |
| `otherUserId` | `Integer` |  |  |
| `otherUserName` | `String` |  |  |
| `ticketId` | `Integer` |  |  |
| `lastMessage` | `String` |  |  |
| `lastMessageType` | `String` |  |  |
| `lastMessageTime` | `LocalDateTime` |  |  |
| `unreadCount` | `long` |  |  |

```json
{
  "roomId": 0,
  "otherUserId": 0,
  "otherUserName": "string",
  "ticketId": 0,
  "lastMessage": "string",
  "lastMessageType": "string",
  "lastMessageTime": "2026-12-31T10:00:00",
  "unreadCount": 0
}
```

### ChatRoomResponse

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `roomId` | `Integer` |  |  |
| `ticketId` | `Integer` |  |  |
| `status` | `ChatStatus` (OPEN, CLOSED) |  |  |

```json
{
  "roomId": 0,
  "ticketId": 0,
  "status": "OPEN"
}
```

### CheckoutResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `paymentIntentId` | `String` |  |  |
| `invoiceId` | `String` |  |  |
| `checkoutUrl` | `String` |  |  |
| `amount` | `Integer` |  |  |
| `payment` | `PaymentSummaryDto` |  | ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة) |

```json
{
  "paymentIntentId": "string",
  "invoiceId": "string",
  "checkoutUrl": "string",
  "amount": 0,
  "payment": {
    "method": "string",
    "stage": "string",
    "originalAmount": 0.0,
    "discountAmount": 0.0,
    "finalAmount": 0.0,
    "finalAmountHalalah": 0,
    "currency": "string",
    "couponCode": "string",
    "status": "string",
    "requestId": 0,
    "paymentIntentId": 0,
    "paymentReference": "string",
    "invoiceId": "string",
    "checkoutUrl": "string",
    "walletBalanceHalalah": 0,
    "METHOD_MOYASAR": null,
    "METHOD_WALLET": null,
    "METHOD_COUPON": null
  }
}
```

### ConfirmFinalMobilePaymentResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `paymentIntentId` | `Integer` |  |  |
| `paymentId` | `String` |  |  |
| `paymentStatus` | `String` |  |  |
| `requestStatus` | `String` |  |  |
| `payment` | `PaymentSummaryDto` |  | ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة) |

```json
{
  "requestId": 0,
  "paymentIntentId": 0,
  "paymentId": "string",
  "paymentStatus": "string",
  "requestStatus": "string",
  "payment": {
    "method": "string",
    "stage": "string",
    "originalAmount": 0.0,
    "discountAmount": 0.0,
    "finalAmount": 0.0,
    "finalAmountHalalah": 0,
    "currency": "string",
    "couponCode": "string",
    "status": "string",
    "requestId": 0,
    "paymentIntentId": 0,
    "paymentReference": "string",
    "invoiceId": "string",
    "checkoutUrl": "string",
    "walletBalanceHalalah": 0,
    "METHOD_MOYASAR": null,
    "METHOD_WALLET": null,
    "METHOD_COUPON": null
  }
}
```

### ConfirmMobilePaymentRequest

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `paymentAttemptId` | `Integer` |  |  |
| `paymentId` | `String` |  |  |

```json
{
  "paymentAttemptId": 0,
  "paymentId": "string"
}
```

### ConfirmMobilePaymentResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `paymentIntentId` | `Integer` |  |  |
| `requestStatus` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `location` | `String` |  |  |
| `appointmentDate` | `String` |  |  |
| `carInfo` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `totalAmount` | `Double` |  |  |
| `paymentAttemptId` | `Integer` |  |  |
| `paymentId` | `String` |  |  |
| `paymentStatus` | `String` |  |  |
| `payment` | `PaymentSummaryDto` |  | ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة) |

```json
{
  "requestId": 0,
  "orderNumber": "string",
  "paymentIntentId": 0,
  "requestStatus": "string",
  "serviceOption": "string",
  "location": "string",
  "appointmentDate": "string",
  "carInfo": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "totalAmount": 0.0,
  "paymentAttemptId": 0,
  "paymentId": "string",
  "paymentStatus": "string",
  "payment": {
    "method": "string",
    "stage": "string",
    "originalAmount": 0.0,
    "discountAmount": 0.0,
    "finalAmount": 0.0,
    "finalAmountHalalah": 0,
    "currency": "string",
    "couponCode": "string",
    "status": "string",
    "requestId": 0,
    "paymentIntentId": 0,
    "paymentReference": "string",
    "invoiceId": "string",
    "checkoutUrl": "string",
    "walletBalanceHalalah": 0,
    "METHOD_MOYASAR": null,
    "METHOD_WALLET": null,
    "METHOD_COUPON": null
  }
}
```

### ContactInfoDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `type` | `String` |  |  |
| `name` | `String` |  |  |
| `phone` | `String` |  |  |
| `email` | `String` |  |  |
| `role` | `String` |  |  |

```json
{
  "type": "string",
  "name": "string",
  "phone": "string",
  "email": "string",
  "role": "string"
}
```

### Coupon

الحزمة: `Model` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `code` | `String` | @NotBlank() | كود الكوبون |
| `discountPercentage` | `Integer` | @Min(value = 1) @Max(value = 100) | نسبة خصم % |
| `fixedDiscount` | `Integer` | @Min(value = 1) | خصم ثابت بالريال |
| `title` | `String` |  |  |
| `description` | `String` |  |  |
| `minimumOrderPrice` | `Integer` | @Min(value = 0) | أقل مبلغ مسموح لتطبيق الكوبون |
| `maxDiscountAmount` | `Integer` | @Min(value = 0) | أقصى خصم لو كان الكوبون نسبة |
| `active` | `boolean = true` |  | هل الكوبون مفعل؟ |
| `autoActivationPending` | `boolean = false` |  |  |
| `expiryDate` | `LocalDate` | @NotNull() | تاريخ الانتهاء |
| `usageLimit` | `Integer` | @NotNull() @Min(value = 1) | عدد مرات الاستخدام المسموحة |
| `usedCount` | `Integer = 0` | @Min(value = 0) | عدد مرات الاستخدام الحالية |
| `oneTimePerUser` | `boolean = false` |  | هل الكوبون لمستخدم واحد فقط؟ |
| `serviceOption` | `ServiceOption` (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) | @NotNull() | الخدمة التي ينطبق عليها الكوبون |
| `eligibleCustomers` | `Set<Customer> = new HashSet<>()` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `updatedAt` | `LocalDateTime` |  |  |
| `activationDate` | `LocalDateTime` |  |  |
| `couponType` | `CouponType = CouponType.GENERAL` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  | ===== KAN-133: نوع الكوبون وقواعده ===== |
| `applicableStage` | `CouponStage = CouponStage.BOTH` (SERVICE, REPORT, BOTH) |  | KAN-136 / KAN-139: الخدمة الأولية أو التقرير أو الاثنين (null = الاثنين كما كان) |
| `owner` | `Customer` | @JsonIgnore | صاحب كوبون التسويق / الأصدقاء والعائلة (يكسب العمولة) |
| `rewardType` | `CouponRewardType` (FIXED, PERCENTAGE) |  |  |
| `rewardValue` | `Double` | @Min(value = 0) | FIXED: ريال لكل استخدام، PERCENTAGE: نسبة من المبلغ المدفوع بعد الخصم |

```json
{
  "id": 0,
  "code": "string",
  "discountPercentage": 0,
  "fixedDiscount": 0,
  "title": "string",
  "description": "string",
  "minimumOrderPrice": 0,
  "maxDiscountAmount": 0,
  "active": false,
  "autoActivationPending": false,
  "expiryDate": "2026-12-31",
  "usageLimit": 0,
  "usedCount": 0,
  "oneTimePerUser": false,
  "serviceOption": "ALL",
  "eligibleCustomers": [
    {
      "id": 0,
      "dateOfBirth": "2026-12-31",
      "user": {
        "id": 0,
        "fullName": "string",
        "fullNameAr": "string",
        "email": "string",
        "password": "string",
        "phoneNumber": "string",
        "notificationsEnabled": false,
        "pendingPhoneNumber": "string",
        "role": "ADMIN",
        "status": "PENDING_VERIFICATION",
        "createdAt": "2026-12-31T10:00:00",
        "customer": null,
        "employee": null,
        "testTechnician": null,
        "testPricing": null
      }
    }
  ],
  "createdAt": "2026-12-31T10:00:00",
  "updatedAt": "2026-12-31T10:00:00",
  "activationDate": "2026-12-31T10:00:00",
  "couponType": "GENERAL",
  "applicableStage": "SERVICE",
  "rewardType": "FIXED",
  "rewardValue": 0.0
}
```

### CouponBalanceDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `marketingBalance` | `long` |  | رصيد كوبون التسويق: يُحوَّل للمحفظة أو يُطلب سحبه |
| `marketingBalanceSar` | `double` |  |  |
| `friendsFamilyBalance` | `long` |  | رصيد كوبون الأصدقاء والعائلة: يُحوَّل للمحفظة فقط |
| `friendsFamilyBalanceSar` | `double` |  |  |
| `withdrawableBalance` | `long` |  | ما يمكن طلب سحبه (= رصيد التسويق) |
| `withdrawableBalanceSar` | `double` |  |  |

```json
{
  "marketingBalance": 0,
  "marketingBalanceSar": 0.0,
  "friendsFamilyBalance": 0,
  "friendsFamilyBalanceSar": 0.0,
  "withdrawableBalance": 0,
  "withdrawableBalanceSar": 0.0
}
```

### CouponBalanceTransactionDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `type` | `CouponBalanceTxType` (EARNED, TRANSFERRED_TO_WALLET, WITHDRAWAL_REQUESTED, WITHDRAWAL_RETURNED) |  |  |
| `balanceKind` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  |  |
| `amount` | `int` |  |  |
| `amountSar` | `double` |  |  |
| `couponCode` | `String` |  |  |
| `orderNumber` | `String` |  |  |
| `withdrawalId` | `Integer` |  |  |
| `reference` | `String` |  |  |
| `note` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "type": "EARNED",
  "balanceKind": "GENERAL",
  "amount": 0,
  "amountSar": 0.0,
  "couponCode": "string",
  "orderNumber": "string",
  "withdrawalId": 0,
  "reference": "string",
  "note": "string",
  "createdAt": "2026-12-31T10:00:00"
}
```

### CouponBalanceTransferRequest

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `balanceKind` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) | @NotNull() | MARKETING أو FRIENDS_FAMILY |
| `amount` | `Integer` | @NotNull() @Min(value = 1) | بالهللة |

```json
{
  "balanceKind": "GENERAL",
  "amount": 0
}
```

### CouponCalculationResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `couponValid` | `Boolean` |  |  |
| `message` | `String` |  |  |
| `originalPrice` | `Double` |  |  |
| `vatAmount` | `Double` |  |  |
| `priceBeforeVat` | `Double` |  |  |
| `discountAmount` | `Double` |  |  |
| `finalPrice` | `Double` |  |  |
| `messageKey` | `String` |  | الرسالة الموحدة (تُملأ تلقائيًا حسب لغة الطلب) |
| `messageAr` | `String` |  |  |
| `messageEn` | `String` |  |  |

```json
{
  "couponValid": false,
  "message": "string",
  "originalPrice": 0.0,
  "vatAmount": 0.0,
  "priceBeforeVat": 0.0,
  "discountAmount": 0.0,
  "finalPrice": 0.0,
  "messageKey": "string",
  "messageAr": "string",
  "messageEn": "string"
}
```

### CouponListDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `title` | `String` |  |  |
| `description` | `String` |  |  |
| `serviceOption` | `ServiceOption` (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) |  |  |
| `code` | `String` |  |  |
| `discountType` | `String` |  |  |
| `discountValue` | `String` |  |  |
| `minimumOrderPrice` | `Integer` |  |  |
| `maxDiscountAmount` | `Integer` |  |  |
| `usedCount` | `Integer` |  |  |
| `usageLimit` | `Integer` |  |  |
| `customerType` | `CouponCustomerType` (ALL_CUSTOMERS, NEW_CUSTOMERS, EXISTING_CUSTOMERS) |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `updatedAt` | `LocalDateTime` |  |  |
| `expiryDate` | `LocalDate` |  |  |
| `active` | `boolean` |  |  |
| `oneTimePerUser` | `Boolean` |  |  |
| `activationDate` | `LocalDateTime` |  |  |
| `couponType` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  | ===== أنواع الكوبونات (KAN-133) ===== |
| `applicableStage` | `CouponStage` (SERVICE, REPORT, BOTH) |  |  |
| `ownerCustomerId` | `Integer` |  |  |
| `rewardType` | `CouponRewardType` (FIXED, PERCENTAGE) |  |  |
| `rewardValue` | `Double` |  |  |
| `eligibleCustomersCount` | `Integer` |  | عدد العملاء الخاصين المرتبطين (KAN-140) |

```json
{
  "id": 0,
  "title": "string",
  "description": "string",
  "serviceOption": "ALL",
  "code": "string",
  "discountType": "string",
  "discountValue": "string",
  "minimumOrderPrice": 0,
  "maxDiscountAmount": 0,
  "usedCount": 0,
  "usageLimit": 0,
  "customerType": "ALL_CUSTOMERS",
  "createdAt": "2026-12-31T10:00:00",
  "updatedAt": "2026-12-31T10:00:00",
  "expiryDate": "2026-12-31",
  "active": false,
  "oneTimePerUser": false,
  "activationDate": "2026-12-31T10:00:00",
  "couponType": "GENERAL",
  "applicableStage": "SERVICE",
  "ownerCustomerId": 0,
  "rewardType": "FIXED",
  "rewardValue": 0.0,
  "eligibleCustomersCount": 0
}
```

### CouponStatsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `totalCoupons` | `Long` |  |  |
| `activeCoupons` | `Long` |  |  |
| `expiringSoon` | `Long` |  |  |

```json
{
  "totalCoupons": 0,
  "activeCoupons": 0,
  "expiringSoon": 0
}
```

### CouponUsageReportDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `couponCode` | `String` |  |  |
| `customerId` | `Integer` |  |  |
| `customerName` | `String` |  |  |
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `paymentStage` | `CouponStage` (SERVICE, REPORT, BOTH) |  |  |
| `discountAmount` | `Double` |  |  |
| `paidAmount` | `Double` |  |  |
| `paymentRef` | `String` |  |  |
| `usedAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "couponCode": "string",
  "customerId": 0,
  "customerName": "string",
  "requestId": 0,
  "orderNumber": "string",
  "paymentStage": "SERVICE",
  "discountAmount": 0.0,
  "paidAmount": 0.0,
  "paymentRef": "string",
  "usedAt": "2026-12-31T10:00:00"
}
```

### CouponWithdrawalCreateRequest

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `amount` | `Integer` | @NotNull() @Min(value = 100) | بالهللة |
| `iban` | `String` | @NotBlank() @Pattern(regexp = "^SA[0-9]{22}$") |  |
| `balanceKind` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  | اختياري: MARKETING (الافتراضي). FRIENDS_FAMILY مرفوض دائمًا (داخل التطبيق فقط) |
| `note` | `String` | @Size(max = 500) |  |

```json
{
  "amount": 0,
  "iban": "string",
  "balanceKind": "GENERAL",
  "note": "string"
}
```

### CouponWithdrawalDecisionRequest

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `payoutReference` | `String` | @Size(max = 100) |  |
| `note` | `String` | @Size(max = 500) |  |

```json
{
  "payoutReference": "string",
  "note": "string"
}
```

### CouponWithdrawalDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `customerId` | `Integer` |  |  |
| `customerName` | `String` |  | للإدارة فقط (null في ردود العميل) |
| `amount` | `int` |  |  |
| `amountSar` | `double` |  |  |
| `status` | `CouponWithdrawalStatus` (PENDING, PAID, REJECTED) |  |  |
| `iban` | `String` |  | الآيبان كاملًا للإدارة فقط (لتنفيذ التحويل)، وnull في ردود العميل |
| `ibanLast4` | `String` |  | آخر 4 أرقام فقط |
| `customerNote` | `String` |  |  |
| `adminNote` | `String` |  |  |
| `payoutReference` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `processedAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "customerId": 0,
  "customerName": "string",
  "amount": 0,
  "amountSar": 0.0,
  "status": "PENDING",
  "iban": "string",
  "ibanLast4": "string",
  "customerNote": "string",
  "adminNote": "string",
  "payoutReference": "string",
  "createdAt": "2026-12-31T10:00:00",
  "processedAt": "2026-12-31T10:00:00"
}
```

### CreateCouponRequest

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `code` | `String` |  |  |
| `title` | `String` |  |  |
| `description` | `String` |  |  |
| `discountPercentage` | `Integer` |  |  |
| `fixedDiscount` | `Integer` |  |  |
| `usageLimit` | `Integer` |  |  |
| `minimumOrderPrice` | `Integer` |  |  |
| `maxDiscountAmount` | `Integer` |  |  |
| `expiryDate` | `LocalDate` |  |  |
| `activationDate` | `LocalDateTime` |  |  |
| `oneTimePerUser` | `Boolean = false` |  |  |
| `eligibleCustomerIds` | `List<Integer>` |  |  |
| `serviceOption` | `ServiceOption` (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) |  |  |
| `couponType` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  | ===== KAN-133..136: نوع الكوبون وقواعده (اختيارية؛ الافتراضي GENERAL و BOTH كما كان) ===== |
| `applicableStage` | `CouponStage` (SERVICE, REPORT, BOTH) |  | SERVICE = الخدمة الأولية، REPORT = بنود التقرير، BOTH = الاثنين |
| `ownerCustomerId` | `Integer` |  | صاحب كوبون التسويق / الأصدقاء والعائلة |
| `rewardType` | `CouponRewardType` (FIXED, PERCENTAGE) |  | عمولة صاحب الكوبون لكل استخدام ناجح: FIXED (ريال) أو PERCENTAGE (% من المدفوع) |
| `rewardValue` | `Double` |  |  |

```json
{
  "code": "string",
  "title": "string",
  "description": "string",
  "discountPercentage": 0,
  "fixedDiscount": 0,
  "usageLimit": 0,
  "minimumOrderPrice": 0,
  "maxDiscountAmount": 0,
  "expiryDate": "2026-12-31",
  "activationDate": "2026-12-31T10:00:00",
  "oneTimePerUser": false,
  "eligibleCustomerIds": [
    0
  ],
  "serviceOption": "ALL",
  "couponType": "GENERAL",
  "applicableStage": "SERVICE",
  "ownerCustomerId": 0,
  "rewardType": "FIXED",
  "rewardValue": 0.0
}
```

### CreatePaymentIntentRequest

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carId` | `Integer` |  |  |
| `serviceOption` | `String` |  |  |
| `problemDescription` | `String` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `hydraulicTruck` | `Boolean` |  |  |
| `couponCode` | `String` |  |  |

```json
{
  "carId": 0,
  "serviceOption": "string",
  "problemDescription": "string",
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "hydraulicTruck": false,
  "couponCode": "string"
}
```

### CreatePaymentRequestDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |

```json
{
  "requestId": 0
}
```

### CreatePaymentSessionDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `paymentMethod` | `PaymentMethod` (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON) |  |  |
| `initialPayment` | `boolean` |  |  |

```json
{
  "requestId": 0,
  "paymentMethod": "APPLE_PAY",
  "initialPayment": false
}
```

### CreateRequestStepDto

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carId` | `Integer` |  |  |
| `serviceOption` | `String` | @NotBlank() |  |
| `hydraulicTruck` | `boolean` |  |  |
| `problemDescription` | `String` | @NotBlank() |  |
| `locationId` | `Integer` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `couponCode` | `String` |  |  |
| `paymentMethod` | `String` |  |  |

```json
{
  "carId": 0,
  "serviceOption": "string",
  "hydraulicTruck": false,
  "problemDescription": "string",
  "locationId": 0,
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "couponCode": "string",
  "paymentMethod": "string"
}
```

### CreateTicketDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` | @NotNull() |  |
| `problemType` | `TicketProblemType` (UNCLEAR_DIAGNOSIS, MECHANICAL, ELECTRICAL, AC_COOLING, TIRES_BRAKES, PERIODIC_MAINTENANCE, BODY_DAMAGE, OTHER, CUSTOMER_REAPPROVAL, CUSTOMER_UNREACHABLE, STAGE_ROLLBACK, PARTS_REPRICING) | @NotNull() |  |
| `priority` | `TicketPriority` (URGENT, IMPORTANT, NOT_URGENT) | @NotNull() |  |
| `description` | `String` | @NotBlank() @Size(max = 1000) |  |
| `reportId` | `Integer` |  | اختياري: التقرير أو القطعة المعنية (يجب أن يتبعا نفس الطلب) |
| `partId` | `Integer` |  |  |
| `targetStage` | `StaffRequestStatus` (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) |  | لتذكرة «الرجوع إلى مرحلة سابقة» (STAGE_ROLLBACK) فقط، وإلزاميان لهذا النوع. لا يُخزَّنان في أعمدة جديدة: يُضافان إلى وصف التذكرة، وتنقل الإدارة الطلب يدويًا. |
| `rollbackReason` | `String` | @Size(max = 500) |  |

```json
{
  "requestId": 0,
  "problemType": "UNCLEAR_DIAGNOSIS",
  "priority": "URGENT",
  "description": "string",
  "reportId": 0,
  "partId": 0,
  "targetStage": "NEW",
  "rollbackReason": "string"
}
```

### CurrentRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceName` | `String` |  |  |
| `status` | `String` |  |  |
| `warrantyRequest` | `Boolean` |  |  |
| `warrantyId` | `Integer` |  |  |
| `warrantyReason` | `WarrantyReason` (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR) |  |  |
| `warrantyStatus` | `WarrantyCustomerStatus` (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED) |  |  |
| `warrantyEligibility` | `WarrantyEligibilityStatus` (PENDING_REVIEW, NOT_COVERED, COVERED) |  |  |
| `requestState` | `String` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "serviceName": "string",
  "status": "string",
  "warrantyRequest": false,
  "warrantyId": 0,
  "warrantyReason": "PREVIOUS_PROBLEM_RETURNED",
  "warrantyStatus": "SUBMITTED",
  "warrantyEligibility": "PENDING_REVIEW",
  "requestState": "string"
}
```

### CustomerAppStats

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `activeCustomers` | `Long` |  |  |
| `todayRequests` | `Long` |  |  |
| `appStatus` | `AppStatus` (READY, CRASHED, CLOSED) |  |  |

```json
{
  "activeCustomers": 0,
  "todayRequests": 0,
  "appStatus": "READY"
}
```

### CustomerApprovalHistoryDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `reports` | `List<PartApprovalReportDto>` |  | كل الإصدارات المرسلة بقراراتها |
| `decisionLog` | `List<PartDecisionHistoryDto>` |  | تسلسل القرارات والسداد |
| `payments` | `List<PartPaymentHistoryDto>` |  | كل محاولات الدفع |

```json
{
  "requestId": 0,
  "reports": [
    {
      "requestId": 0,
      "orderNumber": "string",
      "reportId": 0,
      "reportNumber": "string",
      "version": 0,
      "versionType": "PRICING",
      "pricingCycleNumber": 0,
      "sentAt": "2026-12-31T10:00:00",
      "parts": [
        null
      ],
      "summary": {
        "requestId": 0,
        "reportId": 0,
        "reportVersion": 0,
        "pricingCycleNumber": 0,
        "currentReport": false,
        "decisionStatus": "AWAITING_DECISION",
        "totalParts": 0,
        "approvedCount": 0,
        "rejectedCount": 0,
        "pendingCount": 0,
        "paidCount": 0,
        "paymentInProgressCount": 0,
        "approvedUnpaidCount": 0,
        "dueSubtotal": 0.0,
        "dueDiscount": 0.0,
        "dueVat": 0.0,
        "amountDue": 0.0,
        "readyForRepair": false
      }
    }
  ],
  "decisionLog": [
    {
      "partId": 0,
      "action": "ADDED",
      "oldValue": "string",
      "newValue": "string",
      "pricingCycleNumber": 0,
      "at": "2026-12-31T10:00:00"
    }
  ],
  "payments": [
    {
      "paymentIntentId": 0,
      "status": "PENDING",
      "method": "APPLE_PAY",
      "reportId": 0,
      "reportVersion": 0,
      "pricingCycleNumber": 0,
      "amount": 0.0,
      "couponDiscount": 0.0,
      "createdAt": "2026-12-31T10:00:00",
      "paidAt": "2026-12-31T10:00:00",
      "legacyFullReportPayment": false,
      "parts": [
        null
      ]
    }
  ]
}
```

### CustomerCouponDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `code` | `String` |  |  |
| `title` | `String` |  |  |
| `description` | `String` |  |  |
| `discountPercentage` | `Integer` |  |  |
| `fixedDiscount` | `Integer` |  |  |
| `maxDiscountAmount` | `Integer` |  |  |
| `expiryDate` | `LocalDate` |  |  |
| `serviceOption` | `ServiceOption` (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) |  |  |
| `couponType` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  | نوع الكوبون والمرحلة التي يطبق عليها: SERVICE (الخدمة الأولية) أو REPORT (التقرير) أو BOTH |
| `applicableStage` | `CouponStage` (SERVICE, REPORT, BOTH) |  |  |
| `minimumOrderPrice` | `Integer` |  |  |
| `oneTimePerUser` | `boolean` |  |  |

```json
{
  "id": 0,
  "code": "string",
  "title": "string",
  "description": "string",
  "discountPercentage": 0,
  "fixedDiscount": 0,
  "maxDiscountAmount": 0,
  "expiryDate": "2026-12-31",
  "serviceOption": "ALL",
  "couponType": "GENERAL",
  "applicableStage": "SERVICE",
  "minimumOrderPrice": 0,
  "oneTimePerUser": false
}
```

### CustomerModifyReportDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `parts` | `List<CustomerPartDto>` |  |  |

```json
{
  "parts": [
    {
      "partId": 0,
      "quantity": 0
    }
  ]
}
```

### CustomerPartDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` | @NotNull |  |
| `quantity` | `Integer` | @NotNull @Min(1) |  |

```json
{
  "partId": 0,
  "quantity": 0
}
```

### CustomerRegisterDTO

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fullName` | `String` | @NotBlank |  |
| `phoneNumber` | `String` |  |  |
| `dateOfBirth` | `LocalDate` | @Past |  |

```json
{
  "fullName": "string",
  "phoneNumber": "string",
  "dateOfBirth": "2026-12-31"
}
```

### CustomerReportCardDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `reportNumber` | `String` |  |  |
| `reportName` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `fileUrl` | `String` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceType` | `String` |  |  |
| `reportStatus` | `CustomerReportStatus` (PENDING, APPROVED, REJECTED, UNKNOWN) |  |  |
| `requestState` | `RequestState` (ACTIVE, COMPLETED, CANCELLED) |  |  |
| `reportDate` | `LocalDateTime` |  |  |

```json
{
  "requestId": 0,
  "reportId": 0,
  "reportNumber": "string",
  "reportName": "string",
  "version": 0,
  "versionType": "PRICING",
  "fileUrl": "string",
  "orderNumber": "string",
  "serviceType": "string",
  "reportStatus": "PENDING",
  "requestState": "ACTIVE",
  "reportDate": "2026-12-31T10:00:00"
}
```

### CustomerReportListDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `reportName` | `String` |  |  |
| `status` | `ReportStatus` (PENDING, APPROVED, REJECTED) |  |  |
| `active` | `Boolean` |  |  |

```json
{
  "requestId": 0,
  "orderNumber": "string",
  "serviceOption": "string",
  "reportName": "string",
  "status": "PENDING",
  "active": false
}
```

### CustomerReportPartDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  |  |
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `finalPrice` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `total` | `Double` |  |  |
| `sourcePartId` | `Integer` |  | قرار العميل وحالة السداد لكل قطعة (منفصلتان) |
| `decision` | `PartDecision` (APPROVED, REJECTED) |  |  |
| `paymentStatus` | `PartPaymentStatus` (UNPAID, PAYMENT_IN_PROGRESS, PAID) |  |  |
| `decisionRequired` | `Boolean` |  |  |
| `canChangeDecision` | `Boolean` |  |  |

```json
{
  "partId": 0,
  "name": "string",
  "type": "string",
  "quantity": 0,
  "finalPrice": 0,
  "laborCost": 0,
  "total": 0.0,
  "sourcePartId": 0,
  "decision": "APPROVED",
  "paymentStatus": "UNPAID",
  "decisionRequired": false,
  "canChangeDecision": false
}
```

### CustomerRequestTimelineItemDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `itemType` | `String` |  |  |
| `title` | `String` |  |  |
| `status` | `String` |  |  |
| `description` | `String` |  |  |
| `date` | `LocalDateTime` |  |  |
| `completed` | `Boolean` |  |  |
| `current` | `Boolean` |  |  |
| `reportId` | `Integer` |  |  |
| `reportName` | `String` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `fileUrl` | `String` |  |  |

```json
{
  "itemType": "string",
  "title": "string",
  "status": "string",
  "description": "string",
  "date": "2026-12-31T10:00:00",
  "completed": false,
  "current": false,
  "reportId": 0,
  "reportName": "string",
  "reportNumber": "string",
  "version": 0,
  "versionType": "PRICING",
  "fileUrl": "string"
}
```

### CustomerServiceStats

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `activeEmployees` | `Long` |  |  |
| `todayTickets` | `Long` |  |  |
| `appStatus` | `AppStatus` (READY, CRASHED, CLOSED) |  |  |

```json
{
  "activeEmployees": 0,
  "todayTickets": 0,
  "appStatus": "READY"
}
```

### CustomerWarrantyStatusHistoryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `status` | `WarrantyCustomerStatus` (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED) |  |  |
| `changedAt` | `LocalDateTime` |  |  |

```json
{
  "status": "SUBMITTED",
  "changedAt": "2026-12-31T10:00:00"
}
```

### DashboardContactResponseDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `itemType` | `String` |  |  |
| `contacts` | `List<ContactInfoDto>` |  |  |

```json
{
  "itemType": "string",
  "contacts": [
    {
      "type": "string",
      "name": "string",
      "phone": "string",
      "email": "string",
      "role": "string"
    }
  ]
}
```

### DashboardDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `totalRequests` | `Long` |  |  |
| `requestsGrowthPercentage` | `BigDecimal` |  |  |
| `activeEmployees` | `Long` |  |  |
| `newEmployeesThisMonth` | `Long` |  |  |
| `totalRevenue` | `BigDecimal` |  |  |
| `customerApp` | `CustomerAppStats` |  |  |
| `employeeApp` | `EmployeeAppStats` |  |  |
| `customerService` | `CustomerServiceStats` |  |  |

```json
{
  "totalRequests": 0,
  "requestsGrowthPercentage": 0.0,
  "activeEmployees": 0,
  "newEmployeesThisMonth": 0,
  "totalRevenue": 0.0,
  "customerApp": {
    "activeCustomers": 0,
    "todayRequests": 0,
    "appStatus": "READY"
  },
  "employeeApp": {
    "activeEmployees": 0,
    "todayWorkedRequests": 0,
    "appStatus": "READY"
  },
  "customerService": {
    "activeEmployees": 0,
    "todayTickets": 0,
    "appStatus": "READY"
  }
}
```

### DashboardItemDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `itemType` | `String` |  |  |
| `requestId` | `Integer` |  |  |
| `ticketId` | `Integer` |  |  |
| `warrantyId` | `Integer` |  |  |
| `referenceNumber` | `String` |  |  |
| `customerName` | `String` |  |  |
| `customerPhone` | `String` |  |  |
| `serviceType` | `String` |  |  |
| `totalAmount` | `Double` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `responsibleEmployeeId` | `Integer` |  |  |
| `responsibleEmployeeName` | `String` |  |  |
| `responsibleEmployeeEmail` | `String` |  |  |
| `status` | `String` |  |  |
| `canAssign` | `boolean` |  |  |

```json
{
  "itemType": "string",
  "requestId": 0,
  "ticketId": 0,
  "warrantyId": 0,
  "referenceNumber": "string",
  "customerName": "string",
  "customerPhone": "string",
  "serviceType": "string",
  "totalAmount": 0.0,
  "createdAt": "2026-12-31T10:00:00",
  "responsibleEmployeeId": 0,
  "responsibleEmployeeName": "string",
  "responsibleEmployeeEmail": "string",
  "status": "string",
  "canAssign": false
}
```

### DashboardStatsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `section` | `String` |  |  |
| `total` | `Long` |  |  |
| `statuses` | `List<DashboardStatusCountDto>` |  |  |

```json
{
  "section": "string",
  "total": 0,
  "statuses": [
    {
      "section": "string",
      "status": "string",
      "count": 0
    }
  ]
}
```

### DashboardStatusCountDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `section` | `String` |  |  |
| `status` | `String` |  |  |
| `count` | `Long` |  |  |

```json
{
  "section": "string",
  "status": "string",
  "count": 0
}
```

### DeleteMessageDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `messageId` | `Integer` |  |  |

```json
{
  "messageId": 0
}
```

### DeliveryRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `locationId` | `Integer` | @NotNull |  |
| `deliveryDate` | `LocalDate` | @NotNull |  |
| `deliveryTime` | `LocalTime` | @NotNull |  |

```json
{
  "locationId": 0,
  "deliveryDate": "2026-12-31",
  "deliveryTime": "10:00:00"
}
```

### EmployeeAppStats

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `activeEmployees` | `Long` |  |  |
| `todayWorkedRequests` | `Long` |  |  |
| `appStatus` | `AppStatus` (READY, CRASHED, CLOSED) |  |  |

```json
{
  "activeEmployees": 0,
  "todayWorkedRequests": 0,
  "appStatus": "READY"
}
```

### EmployeeAssignedRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceName` | `String` |  |  |
| `customerName` | `String` |  |  |
| `customerPhone` | `String` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "serviceName": "string",
  "customerName": "string",
  "customerPhone": "string"
}
```

### EmployeeCompletedRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceName` | `String` |  |  |
| `customerName` | `String` |  |  |
| `city` | `String` |  |  |
| `completedAt` | `LocalDateTime` |  |  |
| `status` | `String` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "serviceName": "string",
  "customerName": "string",
  "city": "string",
  "completedAt": "2026-12-31T10:00:00",
  "status": "string"
}
```

### EmployeeDashboardDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `totalEmployees` | `Long` |  |  |
| `technicians` | `Long` |  |  |
| `pricingEmployees` | `Long` |  |  |
| `customerServiceEmployees` | `Long` |  |  |
| `employees` | `List<EmployeeListDto>` |  |  |

```json
{
  "totalEmployees": 0,
  "technicians": 0,
  "pricingEmployees": 0,
  "customerServiceEmployees": 0,
  "employees": [
    {
      "empId": 0,
      "fullName": "string",
      "employeeCode": "string",
      "email": "string",
      "phone": "string",
      "city": "string",
      "jobTitle": "TECHNICIAN",
      "status": "string",
      "joinedAt": "2026-12-31T10:00:00",
      "completedRequests": 0,
      "assignedRequests": 0
    }
  ]
}
```

### EmployeeListDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `empId` | `Integer` |  |  |
| `fullName` | `String` |  |  |
| `employeeCode` | `String` |  |  |
| `email` | `String` |  |  |
| `phone` | `String` |  |  |
| `city` | `String` |  |  |
| `jobTitle` | `JobTitle` (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN) |  |  |
| `status` | `String` |  |  |
| `joinedAt` | `LocalDateTime` |  |  |
| `completedRequests` | `Long` |  |  |
| `assignedRequests` | `Long` |  |  |

```json
{
  "empId": 0,
  "fullName": "string",
  "employeeCode": "string",
  "email": "string",
  "phone": "string",
  "city": "string",
  "jobTitle": "TECHNICIAN",
  "status": "string",
  "joinedAt": "2026-12-31T10:00:00",
  "completedRequests": 0,
  "assignedRequests": 0
}
```

### EmployeeLoginInfo

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fullName` | `String` |  |  |
| `fullNameAr` | `String` |  |  |
| `email` | `String` |  |  |
| `tempPassword` | `String` |  |  |
| `phoneNumber` | `String` |  |  |
| `jobTitle` | `JobTitle` (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN) |  |  |
| `city` | `EmployeeCity` (MAKKAH, JEDDAH) |  |  |
| `employeeCode` | `String` |  |  |

```json
{
  "fullName": "string",
  "fullNameAr": "string",
  "email": "string",
  "tempPassword": "string",
  "phoneNumber": "string",
  "jobTitle": "TECHNICIAN",
  "city": "MAKKAH",
  "employeeCode": "string"
}
```

### EmployeeRegisterDTO

الحزمة: `InpDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fullName` | `String` | @NotBlank |  |
| `phoneNumber` | `String` | @NotBlank |  |
| `email` | `String` | @Email @NotBlank |  |
| `password` | `String` | @NotBlank |  |
| `jobTitle` | `JobTitle` (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN) | @NotBlank |  |

```json
{
  "fullName": "string",
  "phoneNumber": "string",
  "email": "string",
  "password": "string",
  "jobTitle": "TECHNICIAN"
}
```

### EmployeeReportCardDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `reportId` | `Integer` |  |  |
| `reportName` | `String` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `status` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `latest` | `Boolean` |  |  |
| `sent` | `Boolean` |  |  |
| `previewUrl` | `String` |  |  |
| `fileUrl` | `String` |  |  |

```json
{
  "reportId": 0,
  "reportName": "string",
  "reportNumber": "string",
  "version": 0,
  "versionType": "PRICING",
  "status": "string",
  "createdAt": "2026-12-31T10:00:00",
  "latest": false,
  "sent": false,
  "previewUrl": "string",
  "fileUrl": "string"
}
```

### EmployeeRequestActivityDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `eventType` | `String` |  |  |
| `title` | `String` |  |  |
| `status` | `String` |  |  |
| `description` | `String` |  |  |
| `date` | `LocalDateTime` |  |  |
| `completed` | `Boolean` |  |  |
| `current` | `Boolean` |  |  |
| `reportId` | `Integer` |  |  |
| `reportName` | `String` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `fileUrl` | `String` |  |  |

```json
{
  "eventType": "string",
  "title": "string",
  "status": "string",
  "description": "string",
  "date": "2026-12-31T10:00:00",
  "completed": false,
  "current": false,
  "reportId": 0,
  "reportName": "string",
  "reportNumber": "string",
  "version": 0,
  "versionType": "PRICING",
  "fileUrl": "string"
}
```

### EmployeeRequestDetailsDto

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `status` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `customerName` | `String` |  |  |
| `customerPhone` | `String` |  |  |
| `carModelName` | `String` |  |  |
| `carModelNameAr` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `address` | `String` |  |  |
| `locationTitle` | `String` |  |  |
| `locationLatitude` | `Double` |  |  |
| `locationLongitude` | `Double` |  |  |
| `googleMapsUrl` | `String` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `city` | `String` |  | المدينة (شاشة تفاصيل الطلب) |
| `images` | `List<RequestImageDto>` |  |  |
| `timeline` | `List<TimelineItemDto>` |  |  |
| `notes` | `List<RequestNoteDTO>` |  |  |
| `reports` | `List<EmployeeReportCardDto>` |  |  |
| `activityTimeline` | `List<EmployeeRequestActivityDto>` |  |  |
| `receivingImagesCount` | `int` |  |  |
| `minimumReceivingImages` | `int = 5` |  |  |
| `canCompleteReceiving` | `boolean` |  |  |
| `canUploadReceivingImages` | `boolean` |  | يمكن رفع صور الاستلام (الحالة NEW أو RECEIVED) |
| `canStartInspection` | `boolean` |  | يمكن بدء الفحص (الحالة RECEIVED واكتملت 5 صور محفوظة) |
| `problemDescription` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `customerSelectedDelivery` | `Boolean` |  |  |
| `deliveryDate` | `LocalDate` |  |  |
| `deliveryTime` | `LocalTime` |  |  |
| `deliveryDay` | `String` |  |  |
| `deliveryLocation` | `String` |  |  |
| `customerApproved` | `Boolean` |  |  |
| `initialPaid` | `boolean` |  |  |
| `finalPaid` | `boolean` |  |  |
| `paymentStatus` | `PaymentStatus` (PENDING, INITIATED, PAID, EXPIRED, FAILED, REFUNDED) |  |  |
| `paymentMethod` | `PaymentMethod` (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON) |  |  |
| `originalPrice` | `Double` |  |  |
| `discount` | `Double` |  |  |
| `vatAmount` | `Double` |  |  |
| `initialPaymentAmount` | `Double` |  |  |
| `finalPrice` | `Integer` |  |  |
| `remainingAmount` | `Double` |  |  |
| `couponValid` | `Boolean` |  |  |
| `pricingEmployeeName` | `String` |  |  |
| `pricingEmployeePhone` | `String` |  |  |
| `partsRegistered` | `boolean` |  | ======================== إجراءات الطلب (شاشة الفني) ======================== هل سجّل الفني قطعاً + عددها |
| `partsCount` | `int` |  |  |
| `imagesCount` | `int` |  | عدد صور الطلب ("عرض جميع الصور (n)") |
| `pricingEmployeeSelected` | `boolean` |  | هل اختار الفني موظف التسعير (قبل الإرسال) |
| `canSendToPricing` | `boolean` |  | تفعيل زر "إرسال القطع للمسعّر" |
| `warrantyRequest` | `Boolean` |  |  |
| `warrantyStatus` | `WarrantyStatus` (REQUEST_SENT, PENDING_REVIEW, APPROVED, REJECTED, RECEIVED, INSPECTION, REPAIRING, TESTING, DELIVERY_IN_PROGRESS, DELIVERED) |  |  |
| `warrantyDescription` | `String` |  |  |
| `warrantyImages` | `List<WarrantyImageResponseDto>` |  |  |
| `warrantyTimeline` | `List< EmployeeWarrantyStatusHistoryDto>` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "status": "string",
  "serviceOption": "string",
  "customerName": "string",
  "customerPhone": "string",
  "carModelName": "string",
  "carModelNameAr": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "address": "string",
  "locationTitle": "string",
  "locationLatitude": 0.0,
  "locationLongitude": 0.0,
  "googleMapsUrl": "string",
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "city": "string",
  "images": [
    {
      "id": 0,
      "imageUrl": "string",
      "status": "string",
      "uploadedAt": "2026-12-31T10:00:00",
      "receivingSession": false
    }
  ],
  "timeline": [
    {
      "title": "string",
      "status": "NEW",
      "date": "2026-12-31T10:00:00",
      "completed": false,
      "current": false
    }
  ],
  "notes": [
    {
      "id": 0,
      "note": "string",
      "type": "string",
      "employeeId": 0,
      "requestStatus": "NEW",
      "employeeName": "string",
      "createdAt": "2026-12-31T10:00:00"
    }
  ],
  "reports": [
    {
      "reportId": 0,
      "reportName": "string",
      "reportNumber": "string",
      "version": 0,
      "versionType": "PRICING",
      "status": "string",
      "createdAt": "2026-12-31T10:00:00",
      "latest": false,
      "sent": false,
      "previewUrl": "string",
      "fileUrl": "string"
    }
  ],
  "activityTimeline": [
    {
      "eventType": "string",
      "title": "string",
      "status": "string",
      "description": "string",
      "date": "2026-12-31T10:00:00",
      "completed": false,
      "current": false,
      "reportId": 0,
      "reportName": "string",
      "reportNumber": "string",
      "version": 0,
      "versionType": "PRICING",
      "fileUrl": "string"
    }
  ],
  "receivingImagesCount": 0,
  "minimumReceivingImages": 0,
  "canCompleteReceiving": false,
  "canUploadReceivingImages": false,
  "canStartInspection": false,
  "problemDescription": "string",
  "createdAt": "2026-12-31T10:00:00",
  "customerSelectedDelivery": false,
  "deliveryDate": "2026-12-31",
  "deliveryTime": "10:00:00",
  "deliveryDay": "string",
  "deliveryLocation": "string",
  "customerApproved": false,
  "initialPaid": false,
  "finalPaid": false,
  "paymentStatus": "PENDING",
  "paymentMethod": "APPLE_PAY",
  "originalPrice": 0.0,
  "discount": 0.0,
  "vatAmount": 0.0,
  "initialPaymentAmount": 0.0,
  "finalPrice": 0,
  "remainingAmount": 0.0,
  "couponValid": false,
  "pricingEmployeeName": "string",
  "pricingEmployeePhone": "string",
  "partsRegistered": false,
  "partsCount": 0,
  "imagesCount": 0,
  "pricingEmployeeSelected": false,
  "canSendToPricing": false,
  "warrantyRequest": false,
  "warrantyStatus": "REQUEST_SENT",
  "warrantyDescription": "string",
  "warrantyImages": [
    {
      "id": 0,
      "imageUrl": "string",
      "type": "string"
    }
  ],
  "warrantyTimeline": [
    {
      "status": "REQUEST_SENT",
      "changedAt": "2026-12-31T10:00:00",
      "employeeName": "string"
    }
  ]
}
```

### EmployeeRequestResponseDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `requestState` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `problemDescription` | `String` |  |  |
| `status` | `String` |  |  |
| `carModelName` | `String` |  |  |
| `carModelNameAr` | `String` |  |  |
| `address` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `notes` | `List<RequestNoteDTO>` |  |  |
| `warrantyEligible` | `Boolean` |  |  |
| `warrantyRequest` | `Boolean` |  |  |
| `warrantyStatus` | `String` |  |  |
| `warrantyRequestId` | `Integer` |  |  |
| `requestType` | `String` |  |  |
| `warrantyDescription` | `String` |  |  |
| `employeeImagesReceived` | `boolean` |  |  |
| `employeeReportReceived` | `boolean` |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "requestState": "string",
  "serviceOption": "string",
  "problemDescription": "string",
  "status": "string",
  "carModelName": "string",
  "carModelNameAr": "string",
  "address": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "notes": [
    {
      "id": 0,
      "note": "string",
      "type": "string",
      "employeeId": 0,
      "requestStatus": "NEW",
      "employeeName": "string",
      "createdAt": "2026-12-31T10:00:00"
    }
  ],
  "warrantyEligible": false,
  "warrantyRequest": false,
  "warrantyStatus": "string",
  "warrantyRequestId": 0,
  "requestType": "string",
  "warrantyDescription": "string",
  "employeeImagesReceived": false,
  "employeeReportReceived": false,
  "createdAt": "2026-12-31T10:00:00"
}
```

### EmployeeSupportListDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `fullName` | `String` |  |  |
| `employeeCode` | `String` |  |  |
| `email` | `String` |  |  |
| `phone` | `String` |  |  |
| `city` | `String` |  |  |
| `jobTitle` | `JobTitle` (TECHNICIAN, PRICING, CUSTOMER_SERVICE, ADMIN) |  |  |

```json
{
  "id": 0,
  "fullName": "string",
  "employeeCode": "string",
  "email": "string",
  "phone": "string",
  "city": "string",
  "jobTitle": "TECHNICIAN"
}
```

### EmployeeWarrantyDetailsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `warrantyId` | `Integer` |  |  |
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `status` | `WarrantyStatus` (REQUEST_SENT, PENDING_REVIEW, APPROVED, REJECTED, RECEIVED, INSPECTION, REPAIRING, TESTING, DELIVERY_IN_PROGRESS, DELIVERED) |  |  |
| `description` | `String` |  |  |
| `customerName` | `String` |  |  |
| `customerPhone` | `String` |  |  |
| `address` | `String` |  |  |
| `carModelName` | `String` |  |  |
| `carModelNameAr` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `receivingLocation` | `LocationDto` |  |  |
| `receivingDate` | `LocalDate` |  |  |
| `receivingTime` | `LocalTime` |  |  |
| `deliveryLocation` | `LocationDto` |  |  |
| `deliveryDate` | `LocalDate` |  |  |
| `deliveryTime` | `LocalTime` |  |  |
| `images` | `List<WarrantyImageResponseDto>` |  |  |
| `timeline` | `List<EmployeeWarrantyStatusHistoryDto>` |  |  |
| `notes` | `List<RequestNoteDTO>` |  |  |

```json
{
  "warrantyId": 0,
  "requestId": 0,
  "orderNumber": "string",
  "status": "REQUEST_SENT",
  "description": "string",
  "customerName": "string",
  "customerPhone": "string",
  "address": "string",
  "carModelName": "string",
  "carModelNameAr": "string",
  "serviceOption": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "createdAt": "2026-12-31T10:00:00",
  "receivingLocation": {
    "id": 0,
    "lat": 0.0,
    "lng": 0.0,
    "address": "string",
    "title": "string"
  },
  "receivingDate": "2026-12-31",
  "receivingTime": "10:00:00",
  "deliveryLocation": {
    "id": 0,
    "lat": 0.0,
    "lng": 0.0,
    "address": "string",
    "title": "string"
  },
  "deliveryDate": "2026-12-31",
  "deliveryTime": "10:00:00",
  "images": [
    {
      "id": 0,
      "imageUrl": "string",
      "type": "string"
    }
  ],
  "timeline": [
    {
      "status": "REQUEST_SENT",
      "changedAt": "2026-12-31T10:00:00",
      "employeeName": "string"
    }
  ],
  "notes": [
    {
      "id": 0,
      "note": "string",
      "type": "string",
      "employeeId": 0,
      "requestStatus": "NEW",
      "employeeName": "string",
      "createdAt": "2026-12-31T10:00:00"
    }
  ]
}
```

### EmployeeWarrantyStatusHistoryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `status` | `WarrantyStatus` (REQUEST_SENT, PENDING_REVIEW, APPROVED, REJECTED, RECEIVED, INSPECTION, REPAIRING, TESTING, DELIVERY_IN_PROGRESS, DELIVERED) |  |  |
| `changedAt` | `LocalDateTime` |  |  |
| `employeeName` | `String` |  |  |

```json
{
  "status": "REQUEST_SENT",
  "changedAt": "2026-12-31T10:00:00",
  "employeeName": "string"
}
```

### FinalMobilePaymentResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `paymentAttemptId` | `Integer` |  |  |
| `givenId` | `String` |  |  |
| `amount` | `Integer` |  |  |
| `currency` | `String` |  |  |
| `status` | `String` |  |  |
| `payment` | `PaymentSummaryDto` |  | ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة) |

```json
{
  "paymentAttemptId": 0,
  "givenId": "string",
  "amount": 0,
  "currency": "string",
  "status": "string",
  "payment": {
    "method": "string",
    "stage": "string",
    "originalAmount": 0.0,
    "discountAmount": 0.0,
    "finalAmount": 0.0,
    "finalAmountHalalah": 0,
    "currency": "string",
    "couponCode": "string",
    "status": "string",
    "requestId": 0,
    "paymentIntentId": 0,
    "paymentReference": "string",
    "invoiceId": "string",
    "checkoutUrl": "string",
    "walletBalanceHalalah": 0,
    "METHOD_MOYASAR": null,
    "METHOD_WALLET": null,
    "METHOD_COUPON": null
  }
}
```

### FinalPaymentCouponDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `couponCode` | `String` | @NotBlank |  |

```json
{
  "couponCode": "string"
}
```

### HourlyOrdersDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `hour` | `Integer` |  |  |
| `time` | `String` |  |  |
| `orders` | `Long` |  |  |

```json
{
  "hour": 0,
  "time": "string",
  "orders": 0
}
```

### InpCarDto

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carYear` | `Integer` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `mileage` | `Integer` |  |  |
| `brandId` | `Integer` |  |  |
| `modelId` | `Integer` |  |  |

```json
{
  "carYear": 0,
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "mileage": 0,
  "brandId": 0,
  "modelId": 0
}
```

### InvoiceDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `requestId` | `Integer` |  |  |
| `type` | `InvoiceType` (PURCHASE, REPAIR) |  |  |
| `purchaseTaskId` | `Integer` |  |  |
| `repairCycleId` | `Integer` |  |  |
| `repairCycleNumber` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `reportNumber` | `String` |  |  |
| `uploadedByEmployeeId` | `Integer` |  |  |
| `uploadedByName` | `String` |  |  |
| `originalName` | `String` |  |  |
| `contentType` | `String` |  |  |
| `sizeBytes` | `Long` |  |  |
| `note` | `String` |  |  |
| `uploadedAt` | `LocalDateTime` |  |  |
| `downloadPath` | `String` |  |  |

```json
{
  "id": 0,
  "requestId": 0,
  "type": "PURCHASE",
  "purchaseTaskId": 0,
  "repairCycleId": 0,
  "repairCycleNumber": 0,
  "reportId": 0,
  "reportNumber": "string",
  "uploadedByEmployeeId": 0,
  "uploadedByName": "string",
  "originalName": "string",
  "contentType": "string",
  "sizeBytes": 0,
  "note": "string",
  "uploadedAt": "2026-12-31T10:00:00",
  "downloadPath": "string"
}
```

### IstimaraData

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `plate_number` | `String` |  |  |
| `plate_text_ar` | `String` |  |  |
| `plate_text_en` | `String` |  |  |
| `vehicle_make` | `String` |  |  |
| `vehicle_model` | `String` |  |  |
| `model_year` | `String` |  |  |
| `color` | `String` |  |  |
| `vin` | `String` |  |  |
| `owner_name` | `String` |  |  |

```json
{
  "plate_number": "string",
  "plate_text_ar": "string",
  "plate_text_en": "string",
  "vehicle_make": "string",
  "vehicle_model": "string",
  "model_year": "string",
  "color": "string",
  "vin": "string",
  "owner_name": "string"
}
```

### IstimaraResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `success` | `boolean` |  |  |
| `data` | `IstimaraData` |  |  |
| `quality` | `Quality` |  |  |

```json
{
  "success": false,
  "data": {
    "plate_number": "string",
    "plate_text_ar": "string",
    "plate_text_en": "string",
    "vehicle_make": "string",
    "vehicle_model": "string",
    "model_year": "string",
    "color": "string",
    "vin": "string",
    "owner_name": "string"
  },
  "quality": {
    "accepted": false,
    "score": 0.0,
    "issues": [
      "string"
    ],
    "missing_fields": [
      "string"
    ]
  }
}
```

### LocationDto

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `lat` | `Double` |  |  |
| `lng` | `Double` |  |  |
| `address` | `String` |  |  |
| `title` | `String` |  |  |

```json
{
  "id": 0,
  "lat": 0.0,
  "lng": 0.0,
  "address": "string",
  "title": "string"
}
```

### LoginDTO

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `email` | `String` |  |  |
| `password` | `String` |  |  |

```json
{
  "email": "string",
  "password": "string"
}
```

### LoginResponse

الحزمة: `OutDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `token` | `String` |  |  |
| `role` | `UserRole` (ADMIN, EMPLOYEE, CUSTOMER) |  |  |
| `mustChangePassword` | `boolean` |  |  |

```json
{
  "token": "string",
  "role": "ADMIN",
  "mustChangePassword": false
}
```

### MobilePaymentResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `orderId` | `Integer` |  |  |
| `paymentAttemptId` | `Integer` |  |  |
| `givenId` | `String` |  |  |
| `amount` | `Integer` |  |  |
| `currency` | `String` |  |  |
| `description` | `String` |  |  |
| `paymentStatus` | `String` |  |  |
| `payment` | `PaymentSummaryDto` |  | ملخص الدفع الموحد (اختياري، لا يغيّر الحقول السابقة) |

```json
{
  "orderId": 0,
  "paymentAttemptId": 0,
  "givenId": "string",
  "amount": 0,
  "currency": "string",
  "description": "string",
  "paymentStatus": "string",
  "payment": {
    "method": "string",
    "stage": "string",
    "originalAmount": 0.0,
    "discountAmount": 0.0,
    "finalAmount": 0.0,
    "finalAmountHalalah": 0,
    "currency": "string",
    "couponCode": "string",
    "status": "string",
    "requestId": 0,
    "paymentIntentId": 0,
    "paymentReference": "string",
    "invoiceId": "string",
    "checkoutUrl": "string",
    "walletBalanceHalalah": 0,
    "METHOD_MOYASAR": null,
    "METHOD_WALLET": null,
    "METHOD_COUPON": null
  }
}
```

### MonthlyStatisticsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `monthNumber` | `Integer` |  |  |
| `monthName` | `String` |  |  |
| `orders` | `Long` |  |  |
| `revenue` | `BigDecimal` |  |  |

```json
{
  "monthNumber": 0,
  "monthName": "string",
  "orders": 0,
  "revenue": 0.0
}
```

### NotificationActionDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `type` | `NotificationActionType` (NONE, OPEN_ENTITY, OPEN_SECTION, OPEN_APP_LINK) |  |  |
| `entityType` | `NotificationEntityType` (REQUEST, REQUEST_REPORT, QUOTATION, PAYMENT, APPOINTMENT, SERVICE, CHAT, COUPON, WARRANTY, SUPPORT_TICKET) |  |  |
| `entityId` | `String` |  |  |
| `section` | `NotificationSection` (HOME, NOTIFICATIONS, REQUESTS, COUPONS, PROFILE, WARRANTY, SUPPORT, CHAT) |  |  |

```json
{
  "type": "NONE",
  "entityType": "REQUEST",
  "entityId": "string",
  "section": "HOME"
}
```

### NotificationDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `type` | `NotificationType` (REQUEST_CREATED, REQUEST_CANCELLED, REQUEST_STATUS_CHANGED, REQUEST_ASSIGNED, REQUEST_DELIVERED, QUOTATION_CREATED, QUOTATION_SENT, QUOTATION_UPDATED, PAYMENT_REQUIRED, PAYMENT_SUCCEEDED, PAYMENT_FAILED, APPOINTMENT_CONFIRMED, APPOINTMENT_RESCHEDULED, APPOINTMENT_CANCELLED, REPORT_ATTACHED, CAR_RESEIVE_ATTACHED, SERVICE_STARTED, SERVICE_COMPLETED, CHAT_MESSAGE_RECEIVED, COUPON_AVAILABLE, COUPON_EXPIRING, COUPON_APPLIED, CAR_ADDED, ACCOUNT_UPDATED, REFUND_COMPLETED, SUPPORT_TICKET_CREATED, SUPPORT_TICKET_ACCEPTED, SUPPORT_TICKET_SOLVED, WARRANTY_CREATED, WARRANTY_RECEIVING_CONFIRMED, WARRANTY_STATUS_UPDATED, WARRANTY_APPROVED, WARRANTY_RECEIVED, WARRANTY_REJECTED, SYSTEM_ANNOUNCEMENT) |  |  |
| `category` | `NotificationCategory` (REQUEST, QUOTATION, PAYMENT, APPOINTMENT, SERVICE, CHAT, COUPON, SUPPORT, WARRANTY, SYSTEM, ACCOUNT) |  |  |
| `title` | `String` |  |  |
| `body` | `String` |  |  |
| `titleAr` | `String` |  | النسختان معًا لمن يحتاج التبديل محليًا دون طلب جديد |
| `bodyAr` | `String` |  |  |
| `titleEn` | `String` |  |  |
| `bodyEn` | `String` |  |  |
| `language` | `String` |  | لغة title/body: ar أو en |
| `templateKey` | `String` |  | قالب Figma (إن وُجد) |
| `createdAt` | `LocalDateTime` |  |  |
| `readStatus` | `boolean = false` |  |  |
| `readAt` | `LocalDateTime` |  |  |
| `action` | `NotificationActionDto` |  |  |

```json
{
  "id": 0,
  "type": "REQUEST_CREATED",
  "category": "REQUEST",
  "title": "string",
  "body": "string",
  "titleAr": "string",
  "bodyAr": "string",
  "titleEn": "string",
  "bodyEn": "string",
  "language": "string",
  "templateKey": "string",
  "createdAt": "2026-12-31T10:00:00",
  "readStatus": false,
  "readAt": "2026-12-31T10:00:00",
  "action": {
    "type": "NONE",
    "entityType": "REQUEST",
    "entityId": "string",
    "section": "HOME"
  }
}
```

### NotificationListResponse

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `items` | `List<NotificationDto>` |  |  |
| `unreadCount` | `long` |  |  |
| `hasMore` | `boolean` |  |  |
| `nextCursor` | `String` |  |  |

```json
{
  "items": [
    {
      "id": 0,
      "type": "REQUEST_CREATED",
      "category": "REQUEST",
      "title": "string",
      "body": "string",
      "titleAr": "string",
      "bodyAr": "string",
      "titleEn": "string",
      "bodyEn": "string",
      "language": "string",
      "templateKey": "string",
      "createdAt": "2026-12-31T10:00:00",
      "readStatus": false,
      "readAt": "2026-12-31T10:00:00",
      "action": {
        "type": "NONE",
        "entityType": "REQUEST",
        "entityId": "string",
        "section": "HOME"
      }
    }
  ],
  "unreadCount": 0,
  "hasMore": false,
  "nextCursor": "string"
}
```

### OutCarBrandDTO

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `name` | `String` |  |  |
| `nameAr` | `String` |  |  |
| `logoPath` | `String` |  |  |

```json
{
  "id": 0,
  "name": "string",
  "nameAr": "string",
  "logoPath": "string"
}
```

### OutCarDetailsDTO

الحزمة: `OutDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carId` | `Integer` |  |  |
| `ownerName` | `String` |  |  |
| `brandName` | `String` |  |  |
| `brandNameAr` | `String` |  |  |
| `modelName` | `String` |  |  |
| `modelNameAr` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `carYear` | `Integer` |  |  |
| `mileage` | `Integer` |  |  |
| `formImagePath` | `String` |  |  |

```json
{
  "carId": 0,
  "ownerName": "string",
  "brandName": "string",
  "brandNameAr": "string",
  "modelName": "string",
  "modelNameAr": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "carYear": 0,
  "mileage": 0,
  "formImagePath": "string"
}
```

### OutCarModelDTO

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `nameAr` | `String` |  |  |
| `name` | `String` |  |  |

```json
{
  "id": 0,
  "nameAr": "string",
  "name": "string"
}
```

### OutLocationDto

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `lat` | `Double` |  |  |
| `lng` | `Double` |  |  |
| `address` | `String` |  |  |
| `title` | `String` |  |  |

```json
{
  "id": 0,
  "lat": 0.0,
  "lng": 0.0,
  "address": "string",
  "title": "string"
}
```

### OutMyCarDTO

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carId` | `Integer` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `brandNameAr` | `String` |  |  |
| `modelNameAr` | `String` |  |  |
| `carYear` | `Integer` |  |  |
| `carImage` | `String` |  | صورة الموديل أو السيارة |

```json
{
  "carId": 0,
  "plateNumberArabic": "string",
  "brandNameAr": "string",
  "modelNameAr": "string",
  "carYear": 0,
  "carImage": "string"
}
```

### OwnedCouponDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `code` | `String` |  |  |
| `title` | `String` |  |  |
| `couponType` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  |  |
| `rewardType` | `CouponRewardType` (FIXED, PERCENTAGE) |  |  |
| `rewardValue` | `Double` |  |  |
| `active` | `boolean` |  |  |
| `expiryDate` | `LocalDate` |  |  |
| `usageCount` | `long` |  |  |
| `earned` | `long` |  |  |
| `earnedSar` | `double` |  |  |
| `withdrawable` | `boolean` |  | هل يمكن سحب الرصيد الناتج منه |

```json
{
  "id": 0,
  "code": "string",
  "title": "string",
  "couponType": "GENERAL",
  "rewardType": "FIXED",
  "rewardValue": 0.0,
  "active": false,
  "expiryDate": "2026-12-31",
  "usageCount": 0,
  "earned": 0,
  "earnedSar": 0.0,
  "withdrawable": false
}
```

### PartApprovalItemDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `sourcePartId` | `Integer` |  | هوية القطعة عبر الإصدارات |
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `unitPrice` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `decision` | `PartDecision` (APPROVED, REJECTED) |  | null = بانتظار القرار |
| `decidedAt` | `LocalDateTime` |  |  |
| `decisionNote` | `String` |  |  |
| `decisionCarriedFromPayment` | `Boolean` |  | مدفوعة في إصدار سابق: القرار محفوظ ولا يُطلب مجددًا |
| `paymentStatus` | `PartPaymentStatus` (UNPAID, PAYMENT_IN_PROGRESS, PAID) |  |  |
| `paidAt` | `LocalDateTime` |  |  |
| `decisionRequired` | `Boolean` |  | تحتاج قرارًا من العميل الآن |
| `readyForRepair` | `Boolean` |  | معتمدة ومدفوعة |

```json
{
  "sourcePartId": 0,
  "name": "string",
  "type": "string",
  "quantity": 0,
  "unitPrice": 0,
  "laborCost": 0,
  "decision": "APPROVED",
  "decidedAt": "2026-12-31T10:00:00",
  "decisionNote": "string",
  "decisionCarriedFromPayment": false,
  "paymentStatus": "UNPAID",
  "paidAt": "2026-12-31T10:00:00",
  "decisionRequired": false,
  "readyForRepair": false
}
```

### PartApprovalReportDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `reportId` | `Integer` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `pricingCycleNumber` | `Integer` |  |  |
| `sentAt` | `LocalDateTime` |  |  |
| `parts` | `List<PartApprovalItemDto>` |  |  |
| `summary` | `PartApprovalSummaryDto` |  |  |

```json
{
  "requestId": 0,
  "orderNumber": "string",
  "reportId": 0,
  "reportNumber": "string",
  "version": 0,
  "versionType": "PRICING",
  "pricingCycleNumber": 0,
  "sentAt": "2026-12-31T10:00:00",
  "parts": [
    {
      "sourcePartId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "unitPrice": 0,
      "laborCost": 0,
      "decision": "APPROVED",
      "decidedAt": "2026-12-31T10:00:00",
      "decisionNote": "string",
      "decisionCarriedFromPayment": false,
      "paymentStatus": "UNPAID",
      "paidAt": "2026-12-31T10:00:00",
      "decisionRequired": false,
      "readyForRepair": false
    }
  ],
  "summary": {
    "requestId": 0,
    "reportId": 0,
    "reportVersion": 0,
    "pricingCycleNumber": 0,
    "currentReport": false,
    "decisionStatus": "AWAITING_DECISION",
    "totalParts": 0,
    "approvedCount": 0,
    "rejectedCount": 0,
    "pendingCount": 0,
    "paidCount": 0,
    "paymentInProgressCount": 0,
    "approvedUnpaidCount": 0,
    "dueSubtotal": 0.0,
    "dueDiscount": 0.0,
    "dueVat": 0.0,
    "amountDue": 0.0,
    "readyForRepair": false
  }
}
```

### PartApprovalSummaryDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `reportVersion` | `Integer` |  |  |
| `pricingCycleNumber` | `Integer` |  |  |
| `currentReport` | `Boolean` |  | الإصدار الحالي الذي يقبل القرارات والدفع |
| `decisionStatus` | `ReportDecisionStatus` (AWAITING_DECISION, PARTIALLY_DECIDED, ALL_APPROVED, ALL_REJECTED, MIXED) |  |  |
| `totalParts` | `Integer` |  |  |
| `approvedCount` | `Integer` |  |  |
| `rejectedCount` | `Integer` |  |  |
| `pendingCount` | `Integer` |  |  |
| `paidCount` | `Integer` |  |  |
| `paymentInProgressCount` | `Integer` |  |  |
| `approvedUnpaidCount` | `Integer` |  |  |
| `dueSubtotal` | `Double` |  | المبلغ المستحق للقطع المعتمدة غير المدفوعة (قبل كوبون الدفع إن وُجد) |
| `dueDiscount` | `Double` |  |  |
| `dueVat` | `Double` |  |  |
| `amountDue` | `Double` |  |  |
| `readyForRepair` | `Boolean` |  | كل القطع مقرَّرة، والمعتمدة كلها مدفوعة، وقطعة مدفوعة واحدة على الأقل |

```json
{
  "requestId": 0,
  "reportId": 0,
  "reportVersion": 0,
  "pricingCycleNumber": 0,
  "currentReport": false,
  "decisionStatus": "AWAITING_DECISION",
  "totalParts": 0,
  "approvedCount": 0,
  "rejectedCount": 0,
  "pendingCount": 0,
  "paidCount": 0,
  "paymentInProgressCount": 0,
  "approvedUnpaidCount": 0,
  "dueSubtotal": 0.0,
  "dueDiscount": 0.0,
  "dueVat": 0.0,
  "amountDue": 0.0,
  "readyForRepair": false
}
```

### PartChangeDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `partId` | `Integer` |  |  |
| `action` | `PartChangeAction` (ADDED, UPDATED, DELETED, PRICED, APPROVED, REJECTED, PAID) |  |  |
| `changedBy` | `Integer` |  |  |
| `changedByRole` | `String` |  |  |
| `requestStatus` | `StaffRequestStatus` (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) |  |  |
| `pricingCycleNumber` | `Integer` |  |  |
| `oldValue` | `String` |  |  |
| `newValue` | `String` |  |  |
| `changedAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "partId": 0,
  "action": "ADDED",
  "changedBy": 0,
  "changedByRole": "string",
  "requestStatus": "NEW",
  "pricingCycleNumber": 0,
  "oldValue": "string",
  "newValue": "string",
  "changedAt": "2026-12-31T10:00:00"
}
```

### PartDecisionHistoryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  |  |
| `action` | `PartChangeAction` (ADDED, UPDATED, DELETED, PRICED, APPROVED, REJECTED, PAID) |  |  |
| `oldValue` | `String` |  |  |
| `newValue` | `String` |  |  |
| `pricingCycleNumber` | `Integer` |  |  |
| `at` | `LocalDateTime` |  |  |

```json
{
  "partId": 0,
  "action": "ADDED",
  "oldValue": "string",
  "newValue": "string",
  "pricingCycleNumber": 0,
  "at": "2026-12-31T10:00:00"
}
```

### PartDecisionInputDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  | مطلوب في القرارات المجمّعة فقط؛ في مسار القطعة الواحدة يؤخذ من الرابط |
| `decision` | `PartDecision` (APPROVED, REJECTED) | @NotNull() |  |
| `note` | `String` | @Size(max = 500) |  |

```json
{
  "partId": 0,
  "decision": "APPROVED",
  "note": "string"
}
```

### PartDecisionsInputDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `decisions` | `List<PartDecisionInputDto>` | @NotEmpty | قرار واحد على الأقل |

```json
{
  "decisions": [
    {
      "partId": 0,
      "decision": "APPROVED",
      "note": "string"
    }
  ]
}
```

### PartDetailsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `name` | `String` |  |  |
| `type` | `RequestPart` |  |  |
| `quantity` | `Integer` |  |  |
| `estimatedPrice` | `Integer` |  |  |
| `finalPrice` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `totalPrice` | `Integer` |  |  |

```json
{
  "id": 0,
  "name": "string",
  "type": {
    "id": 0,
    "name": "string",
    "type": "string",
    "quantity": 0,
    "notes": "string",
    "finalPrice": 0,
    "laborCost": 0,
    "priced": false,
    "request": {
      "id": 0,
      "orderNumber": "string",
      "car": {
        "id": 0,
        "carYear": 0,
        "plateNumberArabic": "string",
        "plateNumberEnglish": "string",
        "mileage": 0,
        "formImagePath": "string",
        "deleted": false,
        "customer": null,
        "brand": null,
        "model": null
      },
      "serviceOption": "ALL",
      "paymentStatus": "PENDING",
      "problemDescription": "string",
      "hydraulicTruck": false,
      "customer": {
        "id": 0,
        "dateOfBirth": "2026-12-31",
        "user": null
      },
      "coupon": {
        "id": 0,
        "code": "string",
        "discountPercentage": 0,
        "fixedDiscount": 0,
        "title": "string",
        "description": "string",
        "minimumOrderPrice": 0,
        "maxDiscountAmount": 0,
        "active": false,
        "autoActivationPending": false,
        "expiryDate": "2026-12-31",
        "usageLimit": 0,
        "usedCount": 0,
        "oneTimePerUser": false,
        "serviceOption": "ALL",
        "eligibleCustomers": [],
        "createdAt": "2026-12-31T10:00:00",
        "updatedAt": "2026-12-31T10:00:00",
        "activationDate": "2026-12-31T10:00:00",
        "couponType": "GENERAL",
        "applicableStage": "SERVICE",
        "rewardType": "FIXED",
        "rewardValue": 0.0
      },
      "receivedImageUrl": "string",
      "parts": [
        null
      ],
      "appointmentDate": "2026-12-31",
      "appointmentTime": "10:00:00",
      "partsRegisteredAt": "2026-12-31T10:00:00",
      "finalPrice": 0,
      "originalPrice": 0.0,
      "discount": 0.0,
      "vatAmount": 0.0,
      "couponValid": false,
      "pricingMessage": "string",
      "initialPaymentAmount": 0.0,
      "initialPaymentAmountHalalah": 0,
      "initialPaymentMethod": "APPLE_PAY",
      "initialPaymentStatus": "PENDING",
      "remainingAmount": 0.0,
      "nextPaymentMethod": "APPLE_PAY",
      "nextPaymentStatus": "PENDING",
      "reportWrittenAt": "2026-12-31T10:00:00",
      "initialPaid": false,
      "finalPaid": false,
      "initialTransactionId": "string",
      "finalTransactionId": "string",
      "paymentMethod": "APPLE_PAY",
      "staffStatus": "NEW",
      "customerStatus": "PAYMENT_PENDING",
      "pricingStatus": "NEW",
      "stage": "NEW_REQUEST",
      "assignedTechnician": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      },
      "assignedSupportEmployee": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      },
      "assignedPricingEmployee": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      },
      "selectedPricingEmployee": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      },
      "currentEmployee": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      },
      "createdAt": "2026-12-31T10:00:00",
      "receivedAt": "2026-12-31T10:00:00",
      "inspectionAt": "2026-12-31T10:00:00",
      "testingAt": "2026-12-31T10:00:00",
      "pricingAt": "2026-12-31T10:00:00",
      "repairAt": "2026-12-31T10:00:00",
      "deliveredAt": "2026-12-31T10:00:00",
      "lastUpdated": "2026-12-31T10:00:00",
      "pricingStartedAt": "2026-12-31T10:00:00",
      "pricingCompletedAt": "2026-12-31T10:00:00",
      "reportGeneratedAt": "2026-12-31T10:00:00",
      "reportSentAt": "2026-12-31T10:00:00",
      "location": {
        "id": 0,
        "lat": 0.0,
        "lng": 0.0,
        "address": "string",
        "title": "string",
        "city": "string",
        "customer": null
      },
      "paymentId": "string",
      "images": [
        null
      ],
      "deliveryLocation": {
        "id": 0,
        "lat": 0.0,
        "lng": 0.0,
        "address": "string",
        "title": "string",
        "city": "string",
        "customer": null
      },
      "deliveryDate": "2026-12-31",
      "deliveryTime": "10:00:00",
      "customerSelectedDelivery": false,
      "refundMethod": "WALLET",
      "refundStatus": "NOT_REFUNDED",
      "refundAmountHalalah": 0,
      "refundTransactionId": "string",
      "refunded": false,
      "refundedAt": "2026-12-31T10:00:00",
      "cancellationReason": "string",
      "cancellationOtherReason": "string",
      "generalNote": "string"
    },
    "report": {
      "id": 0,
      "version": 0,
      "latest": false,
      "sent": false,
      "createdAt": "2026-12-31T10:00:00",
      "reportNumber": "string",
      "createdBy": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      },
      "request": {
        "id": 0,
        "orderNumber": "string",
        "car": null,
        "serviceOption": "ALL",
        "paymentStatus": "PENDING",
        "problemDescription": "string",
        "hydraulicTruck": false,
        "customer": null,
        "coupon": null,
        "receivedImageUrl": "string",
        "parts": [],
        "appointmentDate": "2026-12-31",
        "appointmentTime": "10:00:00",
        "partsRegisteredAt": "2026-12-31T10:00:00",
        "finalPrice": 0,
        "originalPrice": 0.0,
        "discount": 0.0,
        "vatAmount": 0.0,
        "couponValid": false,
        "pricingMessage": "string",
        "initialPaymentAmount": 0.0,
        "initialPaymentAmountHalalah": 0,
        "initialPaymentMethod": "APPLE_PAY",
        "initialPaymentStatus": "PENDING",
        "remainingAmount": 0.0,
        "nextPaymentMethod": "APPLE_PAY",
        "nextPaymentStatus": "PENDING",
        "reportWrittenAt": "2026-12-31T10:00:00",
        "initialPaid": false,
        "finalPaid": false,
        "initialTransactionId": "string",
        "finalTransactionId": "string",
        "paymentMethod": "APPLE_PAY",
        "staffStatus": "NEW",
        "customerStatus": "PAYMENT_PENDING",
        "pricingStatus": "NEW",
        "stage": "NEW_REQUEST",
        "assignedTechnician": null,
        "assignedSupportEmployee": null,
        "assignedPricingEmployee": null,
        "selectedPricingEmployee": null,
        "currentEmployee": null,
        "createdAt": "2026-12-31T10:00:00",
        "receivedAt": "2026-12-31T10:00:00",
        "inspectionAt": "2026-12-31T10:00:00",
        "testingAt": "2026-12-31T10:00:00",
        "pricingAt": "2026-12-31T10:00:00",
        "repairAt": "2026-12-31T10:00:00",
        "deliveredAt": "2026-12-31T10:00:00",
        "lastUpdated": "2026-12-31T10:00:00",
        "pricingStartedAt": "2026-12-31T10:00:00",
        "pricingCompletedAt": "2026-12-31T10:00:00",
        "reportGeneratedAt": "2026-12-31T10:00:00",
        "reportSentAt": "2026-12-31T10:00:00",
        "location": null,
        "paymentId": "string",
        "images": [],
        "deliveryLocation": null,
        "deliveryDate": "2026-12-31",
        "deliveryTime": "10:00:00",
        "customerSelectedDelivery": false,
        "refundMethod": "WALLET",
        "refundStatus": "NOT_REFUNDED",
        "refundAmountHalalah": 0,
        "refundTransactionId": "string",
        "refunded": false,
        "refundedAt": "2026-12-31T10:00:00",
        "cancellationReason": "string",
        "cancellationOtherReason": "string",
        "generalNote": "string"
      },
      "versionType": "PRICING",
      "pricingCycle": {
        "id": 0,
        "request": null,
        "cycleNumber": 0,
        "technician": null,
        "pricingEmployee": null,
        "status": "SENT",
        "sentAt": "2026-12-31T10:00:00",
        "startedAt": "2026-12-31T10:00:00",
        "pricedAt": "2026-12-31T10:00:00",
        "inspectionCycle": null
      },
      "subtotal": 0.0,
      "discountAmount": 0.0,
      "vatAmount": 0.0,
      "grandTotal": 0.0,
      "sentAt": "2026-12-31T10:00:00",
      "sentBy": {
        "id": 0,
        "jobTitle": "TECHNICIAN",
        "mustChangePassword": false,
        "employeeRole": "TECHNICIAN",
        "employeeCode": "string",
        "city": "MAKKAH",
        "user": null
      }
    },
    "sourcePartId": 0
  },
  "quantity": 0,
  "estimatedPrice": 0,
  "finalPrice": 0,
  "laborCost": 0,
  "totalPrice": 0
}
```

### PartDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `notes` | `String` |  |  |
| `finalPrice` | `Integer` |  | سعر الوحدة: يحدده موظف التسعير، ويستطيع موظف الصيانة تعديله أثناء مراجعة القطع بعد التسعير (حالة REPORT_WRITING) وقبل موافقة العميل. اختياري. |

```json
{
  "name": "string",
  "type": "string",
  "quantity": 0,
  "laborCost": 0,
  "notes": "string",
  "finalPrice": 0
}
```

### PartPaymentHistoryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `paymentIntentId` | `Integer` |  |  |
| `status` | `PaymentStatus` (PENDING, INITIATED, PAID, EXPIRED, FAILED, REFUNDED) |  |  |
| `method` | `PaymentMethod` (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON) |  |  |
| `reportId` | `Integer` |  |  |
| `reportVersion` | `Integer` |  |  |
| `pricingCycleNumber` | `Integer` |  |  |
| `amount` | `Double` |  |  |
| `couponDiscount` | `Double` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `paidAt` | `LocalDateTime` |  |  |
| `legacyFullReportPayment` | `Boolean` |  | دفع كامل للتقرير قبل الدفع لكل قطعة |
| `parts` | `List<Item>` |  |  |

```json
{
  "paymentIntentId": 0,
  "status": "PENDING",
  "method": "APPLE_PAY",
  "reportId": 0,
  "reportVersion": 0,
  "pricingCycleNumber": 0,
  "amount": 0.0,
  "couponDiscount": 0.0,
  "createdAt": "2026-12-31T10:00:00",
  "paidAt": "2026-12-31T10:00:00",
  "legacyFullReportPayment": false,
  "parts": [
    null
  ]
}
```

### PartPaymentHistoryDto.Item

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  |  |
| `sourcePartId` | `Integer` |  |  |
| `name` | `String` |  |  |
| `lineAmount` | `Double` |  |  |
| `status` | `PaymentItemStatus` (PENDING, PAID, FAILED, EXPIRED, DUPLICATE) |  |  |

```json
{
  "partId": 0,
  "sourcePartId": 0,
  "name": "string",
  "lineAmount": 0.0,
  "status": "PENDING"
}
```

### PartPaymentPreviewDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `reportVersion` | `Integer` |  |  |
| `parts` | `List<PartApprovalItemDto>` |  |  |
| `subtotal` | `Double` |  | قبل الخصم |
| `discount` | `Double` |  | خصم كوبون الطلب لهذه الدفعة |
| `vat` | `Double` |  |  |
| `total` | `Double` |  | بعد خصم كوبون الطلب + الضريبة |
| `couponDiscount` | `Double` |  |  |
| `payable` | `Double` |  | المبلغ الذي سيُدفع فعلًا |
| `payableHalalah` | `Integer` |  |  |

```json
{
  "requestId": 0,
  "reportId": 0,
  "reportVersion": 0,
  "parts": [
    {
      "sourcePartId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "unitPrice": 0,
      "laborCost": 0,
      "decision": "APPROVED",
      "decidedAt": "2026-12-31T10:00:00",
      "decisionNote": "string",
      "decisionCarriedFromPayment": false,
      "paymentStatus": "UNPAID",
      "paidAt": "2026-12-31T10:00:00",
      "decisionRequired": false,
      "readyForRepair": false
    }
  ],
  "subtotal": 0.0,
  "discount": 0.0,
  "vat": 0.0,
  "total": 0.0,
  "couponDiscount": 0.0,
  "payable": 0.0,
  "payableHalalah": 0
}
```

### PartReportDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  |  |
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `finalPrice` | `Integer` |  | سعر الوحدة |
| `totalPrice` | `Integer` |  | سعر الوحدة × العدد |
| `laborCost` | `Integer` |  |  |
| `priced` | `Boolean = false` |  |  |
| `notes` | `String` |  |  |
| `paid` | `Boolean` |  | قطعة عمل مدفوعة: معتمدة ومسددة ومقفلة عن التعديل |
| `locked` | `Boolean` |  | مدفوعة أو ضمن عملية دفع قائمة: لا تُعدّل ولا تُحذف ولا يُعاد تسعيرها |

```json
{
  "partId": 0,
  "name": "string",
  "type": "string",
  "quantity": 0,
  "finalPrice": 0,
  "totalPrice": 0,
  "laborCost": 0,
  "priced": false,
  "notes": "string",
  "paid": false,
  "locked": false
}
```

### PartsDetailsDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `notes` | `List<RequestNoteDTO>` |  |  |
| `parts` | `List<PartReportDto>` |  |  |
| `pricingStatus` | `PricingStatus` (NEW, PRICING, PRICED, PURCHASING, DUNE) |  |  |
| `totalParts` | `Integer` |  | مجموع عدد القطع |
| `totalLabor` | `Integer` |  | مجموع الأجور |
| `totalPartsPrice` | `Integer` |  | مجموع أسعار القطع |
| `grandTotal` | `Integer` |  | القطع + الأجور |
| `priced` | `Boolean = false` |  |  |
| `discountAmount` | `Double` |  | «ملخص التقرير»: الخصم (كوبون الطلب) والضريبة 15% والمجموع شامل الضريبة، بنفس حساب التقرير |
| `vatAmount` | `Double` |  |  |
| `totalWithVat` | `Double` |  |  |

```json
{
  "notes": [
    {
      "id": 0,
      "note": "string",
      "type": "string",
      "employeeId": 0,
      "requestStatus": "NEW",
      "employeeName": "string",
      "createdAt": "2026-12-31T10:00:00"
    }
  ],
  "parts": [
    {
      "partId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "finalPrice": 0,
      "totalPrice": 0,
      "laborCost": 0,
      "priced": false,
      "notes": "string",
      "paid": false,
      "locked": false
    }
  ],
  "pricingStatus": "NEW",
  "totalParts": 0,
  "totalLabor": 0,
  "totalPartsPrice": 0,
  "grandTotal": 0,
  "priced": false,
  "discountAmount": 0.0,
  "vatAmount": 0.0,
  "totalWithVat": 0.0
}
```

### PartsSummaryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `problemDescription` | `String` |  | وصف المشكلة (الملاحظة العامة) |
| `pricingEmployeeId` | `Integer` |  | موظف التسعير المختار |
| `pricingEmployeeName` | `String` |  |  |
| `pricingEmployeePhone` | `String` |  |  |
| `partsCount` | `int` |  | عدد السطور (القطع المسجلة) |
| `totalQuantity` | `int` |  | مجموع الكميات |
| `totalLabor` | `int` |  | مجموع الأجور (مرة لكل سطر) |
| `canSend` | `boolean` |  | هل يقدر الفني يضغط "إرسال القطع للمسعّر" |
| `totalPartsPrice` | `Double` |  | «ملخص التقرير»: مجموع القطع، والمجموع شامل 15% ضريبة (يكتمل بعد التسعير) |
| `discountAmount` | `Double` |  |  |
| `vatAmount` | `Double` |  |  |
| `totalWithVat` | `Double` |  |  |

```json
{
  "problemDescription": "string",
  "pricingEmployeeId": 0,
  "pricingEmployeeName": "string",
  "pricingEmployeePhone": "string",
  "partsCount": 0,
  "totalQuantity": 0,
  "totalLabor": 0,
  "canSend": false,
  "totalPartsPrice": 0.0,
  "discountAmount": 0.0,
  "vatAmount": 0.0,
  "totalWithVat": 0.0
}
```

### PaymentGatewaySetting

الحزمة: `Model` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `provider` | `String` |  | APPLE_PAY, MADA, VISA, TABBY, TAMARA, WALLET |
| `apiKey` | `String` |  | المفتاح اللي يجي من شركة الدفع |
| `secretKey` | `String` |  | المفتاح السري |
| `enabled` | `boolean` |  | مفعلة ولا لا |

```json
{
  "id": 0,
  "provider": "string",
  "apiKey": "string",
  "secretKey": "string",
  "enabled": false
}
```

### PaymentResponseDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  | رقم الطلب |
| `paymentMethod` | `PaymentMethod` (APPLE_PAY, MADA, VISA, TAMARA, TABBY, WALLET, BASITAH, COUPON) |  | طريقة الدفع المستخدمة |
| `paid` | `boolean` |  | true إذا الدفع اكتمل مباشرة |
| `initialPaid` | `boolean` |  | true إذا تم دفع الدفعة الأولى |
| `finalPaid` | `boolean` |  | true إذا تم دفع المبلغ النهائي بعد التسعير |
| `amount` | `Integer` |  | المبلغ الذي تم دفعه أو يجب دفعه |
| `errorMessage` | `String` |  | رسالة الخطأ إذا فشل الدفع |

```json
{
  "requestId": 0,
  "paymentMethod": "APPLE_PAY",
  "paid": false,
  "initialPaid": false,
  "finalPaid": false,
  "amount": 0,
  "errorMessage": "string"
}
```

### PaymentSummaryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `method` | `String` |  | MOYASAR أو WALLET أو COUPON (مغطى بالكامل بالكوبون). |
| `stage` | `String` |  | INITIAL (إنشاء الطلب) أو FINAL (دفعة القطع/التقرير) أو WALLET_TOPUP. |
| `originalAmount` | `Double` |  |  |
| `discountAmount` | `Double` |  |  |
| `finalAmount` | `Double` |  |  |
| `finalAmountHalalah` | `Integer` |  |  |
| `currency` | `String = "SAR"` |  |  |
| `couponCode` | `String` |  |  |
| `status` | `String` |  | PREPARED / INITIATED / PAID / FAILED / EXPIRED ... |
| `requestId` | `Integer` |  | الطلب المُنشأ/المدفوع (يظهر عند التأكيد بالكوبون دون محاولة دفع) |
| `paymentIntentId` | `Integer` |  |  |
| `paymentReference` | `String` |  | معرّف Moyasar، أو مرجع المحفظة/الكوبون الداخلي. |
| `invoiceId` | `String` |  |  |
| `checkoutUrl` | `String` |  |  |
| `walletBalanceHalalah` | `Integer` |  | الرصيد المتبقي في المحفظة بالهللة (لمسارات المحفظة). |
| `METHOD_MOYASAR` | `public static final String = "MOYASAR"` |  |  |
| `METHOD_WALLET` | `public static final String = "WALLET"` |  |  |
| `METHOD_COUPON` | `public static final String = "COUPON"` |  |  |

```json
{
  "method": "string",
  "stage": "string",
  "originalAmount": 0.0,
  "discountAmount": 0.0,
  "finalAmount": 0.0,
  "finalAmountHalalah": 0,
  "currency": "string",
  "couponCode": "string",
  "status": "string",
  "requestId": 0,
  "paymentIntentId": 0,
  "paymentReference": "string",
  "invoiceId": "string",
  "checkoutUrl": "string",
  "walletBalanceHalalah": 0,
  "METHOD_MOYASAR": null,
  "METHOD_WALLET": null,
  "METHOD_COUPON": null
}
```

### PeriodDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `calendar` | `String` |  |  |
| `view` | `String` |  |  |
| `year` | `Integer` |  |  |
| `month` | `Integer` |  |  |
| `startDate` | `String` |  |  |
| `endDate` | `String` |  |  |

```json
{
  "calendar": "string",
  "view": "string",
  "year": 0,
  "month": 0,
  "startDate": "string",
  "endDate": "string"
}
```

### PhoneNumberDTO

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `phoneNumber` | `String` | @NotBlank |  |

```json
{
  "phoneNumber": "string"
}
```

### PreviewRequestDto

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `serviceOption` | `String` |  |  |

```json
{
  "serviceOption": "string"
}
```

### PreviewResponseDto

الحزمة: `OutDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `servicePrice` | `double` |  |  |
| `hydraulicTruckPrice` | `double` |  |  |

```json
{
  "servicePrice": 0.0,
  "hydraulicTruckPrice": 0.0
}
```

### PricingCycleDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `cycleNumber` | `Integer` |  |  |
| `status` | `PricingCycleStatus` (SENT, IN_PROGRESS, PRICED) |  |  |
| `technicianId` | `Integer` |  |  |
| `pricingEmployeeId` | `Integer` |  |  |
| `sentAt` | `LocalDateTime` |  |  |
| `startedAt` | `LocalDateTime` |  |  |
| `pricedAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "cycleNumber": 0,
  "status": "SENT",
  "technicianId": 0,
  "pricingEmployeeId": 0,
  "sentAt": "2026-12-31T10:00:00",
  "startedAt": "2026-12-31T10:00:00",
  "pricedAt": "2026-12-31T10:00:00"
}
```

### PricingDocumentDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `type` | `String` |  | PURCHASE_INVOICE \| APPROVAL_REPORT \| PRICING_REPORT |
| `title` | `String` |  |  |
| `fileName` | `String` |  |  |
| `completed` | `boolean` |  | «مكتمل» عند توفر المستند |
| `downloadUrl` | `String` |  | مسار تنزيل/عرض المستند (null إذا لم يكتمل) |

```json
{
  "type": "string",
  "title": "string",
  "fileName": "string",
  "completed": false,
  "downloadUrl": "string"
}
```

### PricingEmployeeOptionDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `employeeId` | `Integer` |  |  |
| `employeeName` | `String` |  |  |
| `phoneNumber` | `String` |  |  |
| `activeRequests` | `long` |  |  |
| `available` | `boolean` |  |  |
| `availabilityStatus` | `String` |  |  |
| `capacityLimit` | `int` |  |  |
| `recommended` | `boolean` |  | الأنسب (أول موظف متاح بالأقل طلبات): التطبيق يحدده تلقائياً مع إمكانية التغيير |

```json
{
  "employeeId": 0,
  "employeeName": "string",
  "phoneNumber": "string",
  "activeRequests": 0,
  "available": false,
  "availabilityStatus": "string",
  "capacityLimit": 0,
  "recommended": false
}
```

### PricingPartDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  |  |
| `finalPrice` | `Integer` |  |  |

```json
{
  "partId": 0,
  "finalPrice": 0
}
```

### PricingRequestCardDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `pricingStatus` | `String` |  |  |
| `serviceOption` | `String` |  | نوع الخدمة |
| `address` | `String` |  | موقع الاستلام |
| `carModelName` | `String` |  | السيارة |
| `carModelNameAr` | `String` |  |  |
| `plateNumberArabic` | `String` |  | اللوحة |
| `plateNumberEnglish` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `reportRejected` | `boolean` |  | رفض العميل تقرير التسعير (Tag «تم رفض التقرير») |
| `tags` | `List<String> = new ArrayList<>()` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "pricingStatus": "string",
  "serviceOption": "string",
  "address": "string",
  "carModelName": "string",
  "carModelNameAr": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "createdAt": "2026-12-31T10:00:00",
  "reportRejected": false,
  "tags": [
    "string"
  ]
}
```

### PricingRequestDetailsDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `pricingStatus` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `technicianName` | `String` |  | الفني |
| `technicianPhone` | `String` |  |  |
| `carModelName` | `String` |  | السيارة |
| `carModelNameAr` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `address` | `String` |  | الموقع |
| `createdAt` | `LocalDateTime` |  |  |
| `problemDescription` | `String` |  | المشكلة |
| `technicianNote` | `String` |  |  |
| `notes` | `List<RequestNoteDTO>` |  | ملاحظات الفني |
| `reportReady` | `Boolean` |  |  |
| `reportVersion` | `Integer` |  |  |
| `timeline` | `List<PricingTimelineDto>` |  | Timeline |
| `reportSent` | `Boolean` |  |  |
| `reportNumber` | `String` |  |  |
| `reportRejected` | `boolean` |  | رفض العميل تقرير التسعير (Tag «تم رفض التقرير») |
| `customerDecision` | `String` |  | «نتيجة التقرير من العميل» لشاشة «تم التسعير + جاري الشراء» (محسوبة، لا تُخزَّن): AWAITING_DECISION \| PARTIALLY_DECIDED \| ALL_APPROVED \| ALL_REJECTED \| MIXED، وnull قبل إرسال التقرير |
| `customerDecisionLabel` | `String` |  |  |
| `documents` | `List<PricingDocumentDto> = new ArrayList<>()` |  | «إجراءات الطلب»: فاتورة الشراء، تقرير الموافقة، تقرير التسعير |
| `tags` | `List<String> = new ArrayList<>()` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "pricingStatus": "string",
  "serviceOption": "string",
  "technicianName": "string",
  "technicianPhone": "string",
  "carModelName": "string",
  "carModelNameAr": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "address": "string",
  "createdAt": "2026-12-31T10:00:00",
  "problemDescription": "string",
  "technicianNote": "string",
  "notes": [
    {
      "id": 0,
      "note": "string",
      "type": "string",
      "employeeId": 0,
      "requestStatus": "NEW",
      "employeeName": "string",
      "createdAt": "2026-12-31T10:00:00"
    }
  ],
  "reportReady": false,
  "reportVersion": 0,
  "timeline": [
    {
      "title": "string",
      "status": "NEW",
      "date": "2026-12-31T10:00:00",
      "completed": false,
      "current": false
    }
  ],
  "reportSent": false,
  "reportNumber": "string",
  "reportRejected": false,
  "customerDecision": "string",
  "customerDecisionLabel": "string",
  "documents": [
    {
      "type": "string",
      "title": "string",
      "fileName": "string",
      "completed": false,
      "downloadUrl": "string"
    }
  ],
  "tags": [
    "string"
  ]
}
```

### PricingRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `parts` | `List<PricingPartDto>` |  |  |

```json
{
  "parts": [
    {
      "partId": 0,
      "finalPrice": 0
    }
  ]
}
```

### PricingResponse

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `couponValid` | `boolean` |  |  |
| `message` | `String` |  |  |
| `originalPrice` | `double` |  |  |
| `discount` | `double` |  |  |
| `vatAmount` | `double` |  |  |
| `finalPrice` | `double` |  |  |
| `messageKey` | `String` |  | الرسالة الموحدة (تُملأ تلقائيًا حسب لغة الطلب) |
| `messageAr` | `String` |  |  |
| `messageEn` | `String` |  |  |

```json
{
  "couponValid": false,
  "message": "string",
  "originalPrice": 0.0,
  "discount": 0.0,
  "vatAmount": 0.0,
  "finalPrice": 0.0,
  "messageKey": "string",
  "messageAr": "string",
  "messageEn": "string"
}
```

### PricingTimelineDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `title` | `String` |  |  |
| `status` | `PricingStatus` (NEW, PRICING, PRICED, PURCHASING, DUNE) |  |  |
| `date` | `LocalDateTime` |  |  |
| `completed` | `boolean` |  |  |
| `current` | `boolean` |  |  |

```json
{
  "title": "string",
  "status": "NEW",
  "date": "2026-12-31T10:00:00",
  "completed": false,
  "current": false
}
```

### PurchasePartDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  | معرّف نسخة القطعة في التقرير |
| `workingPartId` | `Integer` |  |  |
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `notes` | `String` |  |  |

```json
{
  "partId": 0,
  "workingPartId": 0,
  "name": "string",
  "type": "string",
  "quantity": 0,
  "notes": "string"
}
```

### PurchaseSendDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `note` | `String` | @Size(max = 500) |  |

```json
{
  "note": "string"
}
```

### PurchaseTaskDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `taskId` | `Integer` |  |  |
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `reportId` | `Integer` |  |  |
| `reportNumber` | `String` |  |  |
| `reportVersion` | `Integer` |  |  |
| `pricingCycleNumber` | `Integer` |  |  |
| `technicianId` | `Integer` |  |  |
| `technicianName` | `String` |  |  |
| `pricingEmployeeId` | `Integer` |  |  |
| `pricingEmployeeName` | `String` |  |  |
| `sentAt` | `LocalDateTime` |  |  |
| `completedAt` | `LocalDateTime` |  |  |
| `completed` | `boolean` |  |  |
| `note` | `String` |  |  |
| `parts` | `List<PurchasePartDto>` |  |  |
| `invoiceCount` | `int` |  | عدد فواتير الشراء المرفقة (للجميع)؛ تفاصيلها في invoices لمن يحق له الاطلاع فقط. |
| `invoices` | `List<InvoiceDto>` |  |  |

```json
{
  "taskId": 0,
  "requestId": 0,
  "orderNumber": "string",
  "reportId": 0,
  "reportNumber": "string",
  "reportVersion": 0,
  "pricingCycleNumber": 0,
  "technicianId": 0,
  "technicianName": "string",
  "pricingEmployeeId": 0,
  "pricingEmployeeName": "string",
  "sentAt": "2026-12-31T10:00:00",
  "completedAt": "2026-12-31T10:00:00",
  "completed": false,
  "note": "string",
  "parts": [
    {
      "partId": 0,
      "workingPartId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "notes": "string"
    }
  ],
  "invoiceCount": 0,
  "invoices": [
    {
      "id": 0,
      "requestId": 0,
      "type": "PURCHASE",
      "purchaseTaskId": 0,
      "repairCycleId": 0,
      "repairCycleNumber": 0,
      "reportId": 0,
      "reportNumber": "string",
      "uploadedByEmployeeId": 0,
      "uploadedByName": "string",
      "originalName": "string",
      "contentType": "string",
      "sizeBytes": 0,
      "note": "string",
      "uploadedAt": "2026-12-31T10:00:00",
      "downloadPath": "string"
    }
  ]
}
```

### Quality

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `accepted` | `boolean` |  |  |
| `score` | `double` |  |  |
| `issues` | `List<String>` |  |  |
| `missing_fields` | `List<String>` |  |  |

```json
{
  "accepted": false,
  "score": 0.0,
  "issues": [
    "string"
  ],
  "missing_fields": [
    "string"
  ]
}
```

### ReceivedImageDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `imageUrl` | `String` |  |  |

```json
{
  "requestId": 0,
  "imageUrl": "string"
}
```

### RefreshTokenRequestDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `refreshToken` | `String` |  |  |

```json
{
  "refreshToken": "string"
}
```

### RegisterDeviceDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fcmToken` | `String` |  |  |
| `deviceType` | `String` |  |  |

```json
{
  "fcmToken": "string",
  "deviceType": "string"
}
```

### RejectReportDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `customerNote` | `String` | @Size(max = 500) |  |

```json
{
  "customerNote": "string"
}
```

### RejectWarrantyDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `reason` | `String` |  |  |

```json
{
  "reason": "string"
}
```

### RepairReportDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `reportId` | `Integer` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `latest` | `Boolean` |  |  |
| `sent` | `boolean` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `sentAt` | `LocalDateTime` |  |  |
| `createdById` | `Integer` |  |  |
| `pricingCycleId` | `Integer` |  | دورة التسعير المرتبطة بالتقرير (null للتقارير القديمة) |
| `pricingCycleNumber` | `Integer` |  |  |
| `pricingEmployeeId` | `Integer` |  |  |
| `subtotal` | `Double` |  |  |
| `discountAmount` | `Double` |  |  |
| `vatAmount` | `Double` |  |  |
| `grandTotal` | `Double` |  |  |
| `approved` | `Boolean` |  | حالة موافقة العميل: null = بانتظار القرار |
| `parts` | `List<PartReportDto>` |  |  |

```json
{
  "reportId": 0,
  "reportNumber": "string",
  "version": 0,
  "versionType": "PRICING",
  "latest": false,
  "sent": false,
  "createdAt": "2026-12-31T10:00:00",
  "sentAt": "2026-12-31T10:00:00",
  "createdById": 0,
  "pricingCycleId": 0,
  "pricingCycleNumber": 0,
  "pricingEmployeeId": 0,
  "subtotal": 0.0,
  "discountAmount": 0.0,
  "vatAmount": 0.0,
  "grandTotal": 0.0,
  "approved": false,
  "parts": [
    {
      "partId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "finalPrice": 0,
      "totalPrice": 0,
      "laborCost": 0,
      "priced": false,
      "notes": "string",
      "paid": false,
      "locked": false
    }
  ]
}
```

### ReportDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `orderNumber` | `String` |  |  |
| `customerName` | `String` |  |  |
| `carModel` | `String` |  |  |
| `problemDescription` | `String` |  |  |
| `parts` | `List<PartReportDto>` |  |  |
| `totalPartsPrice` | `Integer` |  |  |
| `totalLabor` | `Integer` |  |  |
| `grandTotal` | `Integer` |  |  |
| `inspectionResult` | `String` |  |  |
| `technicianNotes` | `String` |  |  |
| `recommendations` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |

```json
{
  "orderNumber": "string",
  "customerName": "string",
  "carModel": "string",
  "problemDescription": "string",
  "parts": [
    {
      "partId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "finalPrice": 0,
      "totalPrice": 0,
      "laborCost": 0,
      "priced": false,
      "notes": "string",
      "paid": false,
      "locked": false
    }
  ],
  "totalPartsPrice": 0,
  "totalLabor": 0,
  "grandTotal": 0,
  "inspectionResult": "string",
  "technicianNotes": "string",
  "recommendations": "string",
  "createdAt": "2026-12-31T10:00:00",
  "reportNumber": "string",
  "version": 0
}
```

### ReportPreviewDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `reportName` | `String` |  |  |
| `reportNumber` | `String` |  |  |
| `version` | `Integer` |  |  |
| `versionType` | `ReportVersionType` (PRICING, CUSTOMER_MODIFICATION) |  |  |
| `reportDate` | `LocalDateTime` |  |  |
| `fileUrl` | `String` |  |  |
| `orderNumber` | `String` |  |  |
| `customerName` | `String` |  |  |
| `carModel` | `String` |  |  |
| `problemDescription` | `String` |  |  |
| `customerApproved` | `Boolean` |  |  |
| `reportStatus` | `CustomerReportStatus` (PENDING, APPROVED, REJECTED, UNKNOWN) |  |  |
| `parts` | `List<CustomerReportPartDto>` |  |  |
| `totalPartsPrice` | `Integer` |  |  |
| `totalLabor` | `Integer` |  |  |
| `discount` | `Double` |  |  |
| `vatAmount` | `Double` |  |  |
| `serviceType` | `String` |  |  |
| `grandTotal` | `Double` |  |  |
| `subtotal` | `Double` |  |  |
| `afterDiscount` | `Double` |  |  |
| `approvalSummary` | `PartApprovalSummaryDto` |  | ملخص قرارات القطع والمبلغ المستحق للقطع المعتمدة غير المدفوعة |

```json
{
  "requestId": 0,
  "reportId": 0,
  "reportName": "string",
  "reportNumber": "string",
  "version": 0,
  "versionType": "PRICING",
  "reportDate": "2026-12-31T10:00:00",
  "fileUrl": "string",
  "orderNumber": "string",
  "customerName": "string",
  "carModel": "string",
  "problemDescription": "string",
  "customerApproved": false,
  "reportStatus": "PENDING",
  "parts": [
    {
      "partId": 0,
      "name": "string",
      "type": "string",
      "quantity": 0,
      "finalPrice": 0,
      "laborCost": 0,
      "total": 0.0,
      "sourcePartId": 0,
      "decision": "APPROVED",
      "paymentStatus": "UNPAID",
      "decisionRequired": false,
      "canChangeDecision": false
    }
  ],
  "totalPartsPrice": 0,
  "totalLabor": 0,
  "discount": 0.0,
  "vatAmount": 0.0,
  "serviceType": "string",
  "grandTotal": 0.0,
  "subtotal": 0.0,
  "afterDiscount": 0.0,
  "approvalSummary": {
    "requestId": 0,
    "reportId": 0,
    "reportVersion": 0,
    "pricingCycleNumber": 0,
    "currentReport": false,
    "decisionStatus": "AWAITING_DECISION",
    "totalParts": 0,
    "approvedCount": 0,
    "rejectedCount": 0,
    "pendingCount": 0,
    "paidCount": 0,
    "paymentInProgressCount": 0,
    "approvedUnpaidCount": 0,
    "dueSubtotal": 0.0,
    "dueDiscount": 0.0,
    "dueVat": 0.0,
    "amountDue": 0.0,
    "readyForRepair": false
  }
}
```

### ReportSnapshotPartDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  |  |
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `finalPrice` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `totalPrice` | `Integer` |  |  |
| `problemDescription` | `String` |  |  |

```json
{
  "partId": 0,
  "name": "string",
  "type": "string",
  "quantity": 0,
  "finalPrice": 0,
  "laborCost": 0,
  "totalPrice": 0,
  "problemDescription": "string"
}
```

### RequestCyclesDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `inspectionCycles` | `List<InspectionCycleItem>` |  |  |
| `pricingCycles` | `List<PricingCycleItem>` |  |  |
| `purchaseTasks` | `List<PurchaseTaskItem>` |  |  |
| `repairCycles` | `List<RepairCycleItem>` |  |  |

```json
{
  "requestId": 0,
  "inspectionCycles": [
    null
  ],
  "pricingCycles": [
    null
  ],
  "purchaseTasks": [
    null
  ],
  "repairCycles": [
    null
  ]
}
```

### RequestCyclesDto.InspectionCycleItem

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `cycleNumber` | `Integer` |  |  |
| `trigger` | `InspectionCycleTrigger` (INITIAL, TEST_FAILED) |  |  |
| `startedAt` | `LocalDateTime` |  |  |
| `endedAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "cycleNumber": 0,
  "trigger": "INITIAL",
  "startedAt": "2026-12-31T10:00:00",
  "endedAt": "2026-12-31T10:00:00"
}
```

### RequestCyclesDto.PricingCycleItem

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `cycleNumber` | `Integer` |  |  |
| `inspectionCycleNumber` | `Integer` |  |  |
| `status` | `PricingCycleStatus` (SENT, IN_PROGRESS, PRICED) |  |  |
| `pricingEmployeeName` | `String` |  |  |
| `sentAt` | `LocalDateTime` |  |  |
| `pricedAt` | `LocalDateTime` |  |  |
| `reportIds` | `List<Integer>` |  |  |

```json
{
  "id": 0,
  "cycleNumber": 0,
  "inspectionCycleNumber": 0,
  "status": "SENT",
  "pricingEmployeeName": "string",
  "sentAt": "2026-12-31T10:00:00",
  "pricedAt": "2026-12-31T10:00:00",
  "reportIds": [
    0
  ]
}
```

### RequestCyclesDto.PurchaseTaskItem

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `reportNumber` | `String` |  |  |
| `pricingEmployeeName` | `String` |  |  |
| `sentAt` | `LocalDateTime` |  |  |
| `completedAt` | `LocalDateTime` |  |  |
| `invoiceCount` | `int` |  |  |

```json
{
  "id": 0,
  "reportId": 0,
  "reportNumber": "string",
  "pricingEmployeeName": "string",
  "sentAt": "2026-12-31T10:00:00",
  "completedAt": "2026-12-31T10:00:00",
  "invoiceCount": 0
}
```

### RequestCyclesDto.RepairCycleItem

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `cycleNumber` | `Integer` |  |  |
| `reportId` | `Integer` |  |  |
| `purchaseTaskId` | `Integer` |  |  |
| `startedAt` | `LocalDateTime` |  |  |
| `endedAt` | `LocalDateTime` |  |  |
| `endReason` | `RepairCycleEndReason` (MOVED_TO_TESTING, NEW_PARTS) |  |  |
| `invoiceCount` | `int` |  |  |

```json
{
  "id": 0,
  "cycleNumber": 0,
  "reportId": 0,
  "purchaseTaskId": 0,
  "startedAt": "2026-12-31T10:00:00",
  "endedAt": "2026-12-31T10:00:00",
  "endReason": "MOVED_TO_TESTING",
  "invoiceCount": 0
}
```

### RequestDetailsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceName` | `String` |  |  |
| `customerStatus` | `String` |  |  |
| `requestState` | `String` |  | ACTIVE / COMPLETED / CANCELLED |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `totalPrice` | `Double` |  |  |
| `location` | `LocationDto` |  |  |
| `employeeImagesReceived` | `boolean` |  |  |
| `employeeReportReceived` | `boolean` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "serviceName": "string",
  "customerStatus": "string",
  "requestState": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "totalPrice": 0.0,
  "location": {
    "id": 0,
    "lat": 0.0,
    "lng": 0.0,
    "address": "string",
    "title": "string"
  },
  "employeeImagesReceived": false,
  "employeeReportReceived": false
}
```

### RequestHistoryDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `serviceName` | `String` |  |  |
| `carId` | `Integer` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `brandNameAr` | `String` |  |  |
| `modelNameAr` | `String` |  |  |
| `carYear` | `Integer` |  |  |
| `carImage` | `String` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `totalPrice` | `Double` |  |  |
| `canReview` | `Boolean` |  |  |
| `reviewed` | `Boolean` |  |  |
| `warrantyRequest` | `Boolean` |  |  |
| `warrantyId` | `Integer` |  |  |
| `warrantyReason` | `WarrantyReason` (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR) |  |  |
| `warrantyStatus` | `WarrantyCustomerStatus` (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED) |  |  |
| `warrantyEligibility` | `WarrantyEligibilityStatus` (PENDING_REVIEW, NOT_COVERED, COVERED) |  |  |
| `warrantyExpiryDate` | `LocalDate` |  |  |
| `warrantyRemainingDays` | `Long` |  |  |
| `underWarranty` | `Boolean` |  |  |
| `customerStatus` | `String` |  |  |
| `requestState` | `String` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "serviceName": "string",
  "carId": 0,
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "brandNameAr": "string",
  "modelNameAr": "string",
  "carYear": 0,
  "carImage": "string",
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "totalPrice": 0.0,
  "canReview": false,
  "reviewed": false,
  "warrantyRequest": false,
  "warrantyId": 0,
  "warrantyReason": "PREVIOUS_PROBLEM_RETURNED",
  "warrantyStatus": "SUBMITTED",
  "warrantyEligibility": "PENDING_REVIEW",
  "warrantyExpiryDate": "2026-12-31",
  "warrantyRemainingDays": 0,
  "underWarranty": false,
  "customerStatus": "string",
  "requestState": "string"
}
```

### RequestImageDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `imageUrl` | `String` |  |  |
| `status` | `String` |  |  |
| `uploadedAt` | `LocalDateTime` |  |  |
| `receivingSession` | `Boolean` |  |  |

```json
{
  "id": 0,
  "imageUrl": "string",
  "status": "string",
  "uploadedAt": "2026-12-31T10:00:00",
  "receivingSession": false
}
```

### RequestNoteDTO

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `note` | `String` |  |  |
| `type` | `String` |  |  |
| `employeeId` | `Integer` |  |  |
| `requestStatus` | `StaffRequestStatus` (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) |  |  |
| `employeeName` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "note": "string",
  "type": "string",
  "employeeId": 0,
  "requestStatus": "NEW",
  "employeeName": "string",
  "createdAt": "2026-12-31T10:00:00"
}
```

### RequestNotificationSummaryDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `orderNumber` | `String` |  |  |
| `customerName` | `String` |  |  |
| `orderValue` | `Double` |  |  |
| `requestSource` | `String` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `assignedTechnicianName` | `String` |  |  |

```json
{
  "orderNumber": "string",
  "customerName": "string",
  "orderValue": 0.0,
  "requestSource": "string",
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "assignedTechnicianName": "string"
}
```

### RequestResponseDto

الحزمة: `OutDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `status` | `String` |  |  |
| `warrantyRequest` | `Boolean` |  |  |
| `warrantyStatus` | `String` |  |  |
| `totalPrice` | `Double` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `hydraulicTruck` | `boolean` |  |  |
| `paymentMethod` | `String` |  |  |
| `paymentStatus` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `location` | `LocationDto` |  |  |
| `originalPrice` | `Double` |  |  |
| `discount` | `Double` |  |  |
| `vatAmount` | `Double` |  |  |
| `couponValid` | `Boolean` |  |  |
| `pricingMessage` | `String` |  |  |
| `amountPaid` | `Double` |  |  |
| `amountPaidHalalah` | `Integer` |  |  |
| `initialPaymentMethod` | `String` |  |  |
| `initialPaymentStatus` | `String` |  |  |
| `remainingAmount` | `Double` |  |  |
| `nextPaymentMethod` | `String` |  |  |
| `nextPaymentStatus` | `String` |  |  |
| `payment` | `PaymentSummaryDto` |  | ملخص آخر عملية دفع في هذه الاستجابة (اختياري) |

```json
{
  "id": 0,
  "orderNumber": "string",
  "status": "string",
  "warrantyRequest": false,
  "warrantyStatus": "string",
  "totalPrice": 0.0,
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "hydraulicTruck": false,
  "paymentMethod": "string",
  "paymentStatus": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "location": {
    "id": 0,
    "lat": 0.0,
    "lng": 0.0,
    "address": "string",
    "title": "string"
  },
  "originalPrice": 0.0,
  "discount": 0.0,
  "vatAmount": 0.0,
  "couponValid": false,
  "pricingMessage": "string",
  "amountPaid": 0.0,
  "amountPaidHalalah": 0,
  "initialPaymentMethod": "string",
  "initialPaymentStatus": "string",
  "remainingAmount": 0.0,
  "nextPaymentMethod": "string",
  "nextPaymentStatus": "string",
  "payment": {
    "method": "string",
    "stage": "string",
    "originalAmount": 0.0,
    "discountAmount": 0.0,
    "finalAmount": 0.0,
    "finalAmountHalalah": 0,
    "currency": "string",
    "couponCode": "string",
    "status": "string",
    "requestId": 0,
    "paymentIntentId": 0,
    "paymentReference": "string",
    "invoiceId": "string",
    "checkoutUrl": "string",
    "walletBalanceHalalah": 0,
    "METHOD_MOYASAR": null,
    "METHOD_WALLET": null,
    "METHOD_COUPON": null
  }
}
```

### RequestReviewDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `rating` | `Integer` |  |  |
| `comment` | `String` |  |  |

```json
{
  "rating": 0,
  "comment": "string"
}
```

### RequestSummaryDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `status` | `String` |  |  |
| `stage` | `String` |  |  |
| `customerName` | `String` |  |  |
| `customerPhone` | `String` |  |  |
| `assignedTechnician` | `String` |  |  |
| `serviceName` | `String` |  |  |
| `city` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  | 👈 مهم |

```json
{
  "id": 0,
  "orderNumber": "string",
  "status": "string",
  "stage": "string",
  "customerName": "string",
  "customerPhone": "string",
  "assignedTechnician": "string",
  "serviceName": "string",
  "city": "string",
  "createdAt": "2026-12-31T10:00:00"
}
```

### ResetAdminPasswordDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `email` | `String` | @NotBlank |  |
| `newPassword` | `String` | @NotBlank |  |
| `confirmPassword` | `String` | @NotBlank |  |

```json
{
  "email": "string",
  "newPassword": "string",
  "confirmPassword": "string"
}
```

### ResetPasswordDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `resetToken` | `String` | @NotEmpty |  |
| `newPassword` | `String` |  |  |
| `confirmPassword` | `String` | @NotEmpty |  |

```json
{
  "resetToken": "string",
  "newPassword": "string",
  "confirmPassword": "string"
}
```

### SendMessageDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `roomId` | `Integer` | @NotNull |  |
| `type` | `MessageType` (TEXT, IMAGE, FILE, VOICE, SYSTEM) | @NotNull |  |
| `message` | `String` |  |  |
| `fileUrl` | `String` |  |  |
| `fileName` | `String` |  |  |
| `fileSize` | `Long` |  |  |
| `voiceDuration` | `Integer` |  |  |

```json
{
  "roomId": 0,
  "type": "TEXT",
  "message": "string",
  "fileUrl": "string",
  "fileName": "string",
  "fileSize": 0,
  "voiceDuration": 0
}
```

### SendOtpDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `phoneNumber` | `String` | @NotEmpty |  |

```json
{
  "phoneNumber": "string"
}
```

### SlotDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `time` | `LocalTime` |  |  |
| `status` | `AppointmentSlotStatus` (AVAILABLE, BOOKED, PENDING) |  |  |

```json
{
  "time": "10:00:00",
  "status": "AVAILABLE"
}
```

### StatisticsDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `totalOrders` | `Long` |  |  |
| `ordersGrowthPercentage` | `BigDecimal` |  |  |
| `revenue` | `BigDecimal` |  |  |
| `revenueGrowthPercentage` | `BigDecimal` |  |  |
| `newCustomers` | `Long` |  |  |
| `activeCustomers` | `Long` |  |  |
| `monthlyStatistics` | `List<MonthlyStatisticsDto>` |  |  |
| `hourlyOrders` | `List<HourlyOrdersDto>` |  |  |
| `availableYears` | `List<Integer>` |  |  |
| `period` | `PeriodDto` |  |  |

```json
{
  "totalOrders": 0,
  "ordersGrowthPercentage": 0.0,
  "revenue": 0.0,
  "revenueGrowthPercentage": 0.0,
  "newCustomers": 0,
  "activeCustomers": 0,
  "monthlyStatistics": [
    {
      "monthNumber": 0,
      "monthName": "string",
      "orders": 0,
      "revenue": 0.0
    }
  ],
  "hourlyOrders": [
    {
      "hour": 0,
      "time": "string",
      "orders": 0
    }
  ],
  "availableYears": [
    0
  ],
  "period": {
    "calendar": "string",
    "view": "string",
    "year": 0,
    "month": 0,
    "startDate": "string",
    "endDate": "string"
  }
}
```

### SupportEmployeeDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `fullName` | `String` |  |  |
| `employeeCode` | `String` |  |  |
| `email` | `String` |  |  |
| `phone` | `String` |  |  |
| `city` | `String` |  |  |
| `jobTitle` | `String` |  |  |

```json
{
  "id": 0,
  "fullName": "string",
  "employeeCode": "string",
  "email": "string",
  "phone": "string",
  "city": "string",
  "jobTitle": "string"
}
```

### TechnicianPartStatusDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `partId` | `Integer` |  | قطعة العمل |
| `name` | `String` |  |  |
| `type` | `String` |  |  |
| `quantity` | `Integer` |  |  |
| `unitPrice` | `Integer` |  |  |
| `laborCost` | `Integer` |  |  |
| `lastReportVersion` | `Integer` |  | آخر إصدار مرسل يحتوي القطعة |
| `decision` | `PartDecision` (APPROVED, REJECTED) |  |  |
| `paymentStatus` | `PartPaymentStatus` (UNPAID, PAYMENT_IN_PROGRESS, PAID) |  |  |
| `paidAt` | `LocalDateTime` |  |  |
| `locked` | `Boolean` |  | مدفوعة أو قيد الدفع: لا تُعدّل |
| `readyForRepair` | `Boolean` |  |  |

```json
{
  "partId": 0,
  "name": "string",
  "type": "string",
  "quantity": 0,
  "unitPrice": 0,
  "laborCost": 0,
  "lastReportVersion": 0,
  "decision": "APPROVED",
  "paymentStatus": "UNPAID",
  "paidAt": "2026-12-31T10:00:00",
  "locked": false,
  "readyForRepair": false
}
```

### TicketDetailsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `ticketNumber` | `String` |  |  |
| `serviceOption` | `String` |  |  |
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `customerName` | `String` |  |  |
| `customerPhone` | `String` |  |  |
| `carModel` | `String` |  |  |
| `city` | `String` |  |  |
| `problemType` | `TicketProblemType` (UNCLEAR_DIAGNOSIS, MECHANICAL, ELECTRICAL, AC_COOLING, TIRES_BRAKES, PERIODIC_MAINTENANCE, BODY_DAMAGE, OTHER, CUSTOMER_REAPPROVAL, CUSTOMER_UNREACHABLE, STAGE_ROLLBACK, PARTS_REPRICING) |  |  |
| `priority` | `TicketPriority` (URGENT, IMPORTANT, NOT_URGENT) |  |  |
| `status` | `TicketStatus` (ACTIVE, IN_PROGRESS, SOLVED) |  |  |
| `adminDecision` | `String` |  | قرار الإدارة على تذكرة الرجوع: ACCEPTED \| REJECTED \| null (من وصف التذكرة، دون عمود جديد) |
| `description` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `updatedAt` | `LocalDateTime` |  |  |
| `address` | `String` |  |  |
| `plateArabic` | `String` |  |  |
| `plateEnglish` | `String` |  |  |
| `acceptedByCustomerService` | `Boolean` |  |  |
| `acceptedAt` | `LocalDateTime` |  |  |
| `solvedAt` | `LocalDateTime` |  |  |
| `assignedSupportEmployeeName` | `String` |  |  |
| `assignedSupportEmployeePhone` | `String` |  |  |
| `assignedSupportEmployee` | `String` |  |  |
| `reportId` | `Integer` |  | ارتباط اختياري بالتقرير/القطعة |
| `partId` | `Integer` |  |  |

```json
{
  "id": 0,
  "ticketNumber": "string",
  "serviceOption": "string",
  "requestId": 0,
  "orderNumber": "string",
  "customerName": "string",
  "customerPhone": "string",
  "carModel": "string",
  "city": "string",
  "problemType": "UNCLEAR_DIAGNOSIS",
  "priority": "URGENT",
  "status": "ACTIVE",
  "adminDecision": "string",
  "description": "string",
  "createdAt": "2026-12-31T10:00:00",
  "updatedAt": "2026-12-31T10:00:00",
  "address": "string",
  "plateArabic": "string",
  "plateEnglish": "string",
  "acceptedByCustomerService": false,
  "acceptedAt": "2026-12-31T10:00:00",
  "solvedAt": "2026-12-31T10:00:00",
  "assignedSupportEmployeeName": "string",
  "assignedSupportEmployeePhone": "string",
  "assignedSupportEmployee": "string",
  "reportId": 0,
  "partId": 0
}
```

### TicketListDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `ticketNumber` | `String` |  |  |
| `orderNumber` | `String` |  |  |
| `requestId` | `Integer` |  |  |
| `customerName` | `String` |  |  |
| `problemType` | `TicketProblemType` (UNCLEAR_DIAGNOSIS, MECHANICAL, ELECTRICAL, AC_COOLING, TIRES_BRAKES, PERIODIC_MAINTENANCE, BODY_DAMAGE, OTHER, CUSTOMER_REAPPROVAL, CUSTOMER_UNREACHABLE, STAGE_ROLLBACK, PARTS_REPRICING) |  |  |
| `description` | `String` |  |  |
| `priority` | `TicketPriority` (URGENT, IMPORTANT, NOT_URGENT) |  |  |
| `status` | `TicketStatus` (ACTIVE, IN_PROGRESS, SOLVED) |  |  |
| `acceptedByCustomerService` | `Boolean` |  |  |
| `createdByEmployeeName` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "ticketNumber": "string",
  "orderNumber": "string",
  "requestId": 0,
  "customerName": "string",
  "problemType": "UNCLEAR_DIAGNOSIS",
  "description": "string",
  "priority": "URGENT",
  "status": "ACTIVE",
  "acceptedByCustomerService": false,
  "createdByEmployeeName": "string",
  "createdAt": "2026-12-31T10:00:00"
}
```

### TicketResponseDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `ticketNumber` | `String` |  |  |
| `orderNumber` | `String` |  |  |
| `requestId` | `Integer` |  |  |
| `carModel` | `String` |  |  |
| `problemType` | `TicketProblemType` (UNCLEAR_DIAGNOSIS, MECHANICAL, ELECTRICAL, AC_COOLING, TIRES_BRAKES, PERIODIC_MAINTENANCE, BODY_DAMAGE, OTHER, CUSTOMER_REAPPROVAL, CUSTOMER_UNREACHABLE, STAGE_ROLLBACK, PARTS_REPRICING) |  |  |
| `priority` | `TicketPriority` (URGENT, IMPORTANT, NOT_URGENT) |  |  |
| `status` | `TicketStatus` (ACTIVE, IN_PROGRESS, SOLVED) |  |  |
| `adminDecision` | `String` |  | قرار الإدارة على تذكرة الرجوع: ACCEPTED \| REJECTED \| null (من وصف التذكرة، دون عمود جديد) |
| `plateArabic` | `String` |  |  |
| `plateEnglish` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `reportId` | `Integer` |  | ارتباط اختياري بالتقرير/القطعة |
| `partId` | `Integer` |  |  |

```json
{
  "id": 0,
  "ticketNumber": "string",
  "orderNumber": "string",
  "requestId": 0,
  "carModel": "string",
  "problemType": "UNCLEAR_DIAGNOSIS",
  "priority": "URGENT",
  "status": "ACTIVE",
  "adminDecision": "string",
  "plateArabic": "string",
  "plateEnglish": "string",
  "createdAt": "2026-12-31T10:00:00",
  "reportId": 0,
  "partId": 0
}
```

### TicketSupportCountDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `active` | `long` |  |  |
| `inProgress` | `long` |  |  |
| `solved` | `long` |  |  |

```json
{
  "active": 0,
  "inProgress": 0,
  "solved": 0
}
```

### TimelineItemDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `title` | `String` |  | اسم المرحلة |
| `status` | `StaffRequestStatus` (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) |  | الستاتس الحقيقي |
| `date` | `LocalDateTime` |  |  |
| `completed` | `Boolean` |  |  |
| `current` | `Boolean` |  |  |

```json
{
  "title": "string",
  "status": "NEW",
  "date": "2026-12-31T10:00:00",
  "completed": false,
  "current": false
}
```

### TokenResponseDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `accessToken` | `String` |  |  |
| `refreshToken` | `String` |  |  |
| `accessTokenExpiresIn` | `long` |  |  |
| `refreshTokenExpiresIn` | `long` |  |  |
| `tokenType` | `String` |  |  |

```json
{
  "accessToken": "string",
  "refreshToken": "string",
  "accessTokenExpiresIn": 0,
  "refreshTokenExpiresIn": 0,
  "tokenType": "string"
}
```

### TypingDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `roomId` | `Integer` |  |  |
| `typing` | `Boolean` |  |  |

```json
{
  "roomId": 0,
  "typing": false
}
```

### UnregisterDeviceDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fcmToken` | `String` |  |  |

```json
{
  "fcmToken": "string"
}
```

### UpdateCouponRequest

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `title` | `String` |  |  |
| `description` | `String` |  |  |
| `serviceOption` | `ServiceOption` (ALL, FULL_MAINTENANCE, BODY_PAINT, ELECTRONIC_CHECK) |  |  |
| `code` | `String` |  |  |
| `discountPercentage` | `Integer` |  |  |
| `fixedDiscount` | `Integer` |  |  |
| `maxDiscountAmount` | `Integer` |  |  |
| `minimumOrderPrice` | `Integer` |  |  |
| `usageLimit` | `Integer` |  |  |
| `customerType` | `CouponCustomerType` (ALL_CUSTOMERS, NEW_CUSTOMERS, EXISTING_CUSTOMERS) |  |  |
| `expiryDate` | `LocalDate` |  |  |
| `updatedAt` | `LocalDateTime` |  |  |
| `activationDate` | `LocalDateTime` |  |  |
| `eligibleCustomerIds` | `List<Integer>` |  | العملاء الخاصون: null = بدون تغيير، [] = إزالة التخصيص |
| `oneTimePerUser` | `Boolean` |  |  |
| `couponType` | `CouponType` (GENERAL, MARKETING, FRIENDS_FAMILY, PERSONAL) |  | ===== KAN-133..136: نوع الكوبون وقواعده (اختيارية؛ الافتراضي GENERAL و BOTH كما كان) ===== |
| `applicableStage` | `CouponStage` (SERVICE, REPORT, BOTH) |  | SERVICE = الخدمة الأولية، REPORT = بنود التقرير، BOTH = الاثنين |
| `ownerCustomerId` | `Integer` |  | صاحب كوبون التسويق / الأصدقاء والعائلة |
| `rewardType` | `CouponRewardType` (FIXED, PERCENTAGE) |  | عمولة صاحب الكوبون لكل استخدام ناجح: FIXED (ريال) أو PERCENTAGE (% من المدفوع) |
| `rewardValue` | `Double` |  |  |

```json
{
  "title": "string",
  "description": "string",
  "serviceOption": "ALL",
  "code": "string",
  "discountPercentage": 0,
  "fixedDiscount": 0,
  "maxDiscountAmount": 0,
  "minimumOrderPrice": 0,
  "usageLimit": 0,
  "customerType": "ALL_CUSTOMERS",
  "expiryDate": "2026-12-31",
  "updatedAt": "2026-12-31T10:00:00",
  "activationDate": "2026-12-31T10:00:00",
  "eligibleCustomerIds": [
    0
  ],
  "oneTimePerUser": false,
  "couponType": "GENERAL",
  "applicableStage": "SERVICE",
  "ownerCustomerId": 0,
  "rewardType": "FIXED",
  "rewardValue": 0.0
}
```

### UpdateEmployeeProfileDTO

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `firstName` | `String` |  |  |
| `middleName` | `String` |  |  |
| `lastName` | `String` |  |  |

```json
{
  "firstName": "string",
  "middleName": "string",
  "lastName": "string"
}
```

### UpdatePartsDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `parts` | `List<PartDto>` |  |  |
| `laborCost` | `Integer` |  | أجور العمل |

```json
{
  "parts": [
    {
      "name": "string",
      "type": "string",
      "quantity": 0,
      "laborCost": 0,
      "notes": "string",
      "finalPrice": 0
    }
  ],
  "laborCost": 0
}
```

### UpdateProfileDTO

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `firstName` | `String` |  |  |
| `middleName` | `String` |  |  |
| `lastName` | `String` |  |  |
| `dateOfBirth` | `LocalDate` |  |  |

```json
{
  "firstName": "string",
  "middleName": "string",
  "lastName": "string",
  "dateOfBirth": "2026-12-31"
}
```

### UpdateRequestDto

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carId` | `Integer` |  |  |
| `serviceOption` | `String` |  |  |
| `hydraulicTruck` | `Boolean` |  |  |
| `problemDescription` | `String` |  |  |
| `locationId` | `Integer` |  |  |
| `appointmentDate` | `LocalDate` |  |  |
| `appointmentTime` | `LocalTime` |  |  |
| `couponCode` | `String` |  |  |
| `paymentMethod` | `String` |  |  |

```json
{
  "carId": 0,
  "serviceOption": "string",
  "hydraulicTruck": false,
  "problemDescription": "string",
  "locationId": 0,
  "appointmentDate": "2026-12-31",
  "appointmentTime": "10:00:00",
  "couponCode": "string",
  "paymentMethod": "string"
}
```

### UpdateStatusDTO

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `status` | `StaffRequestStatus` (NEW, RECEIVED, INSPECTION_IN_PROGRESS, TESTING, PARTS_REGISTERING, PRICING, REPORT_WRITING, PURCHASING, REPAIRING, DELIVERY_IN_PROGRESS, DELIVERED) |  |  |
| `note` | `String` |  |  |

```json
{
  "status": "NEW",
  "note": "string"
}
```

### UpdateTicketStatusDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `status` | `TicketStatus` (ACTIVE, IN_PROGRESS, SOLVED) | @NotNull |  |

```json
{
  "status": "ACTIVE"
}
```

### UploadResponse

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fileUrl` | `String` |  |  |
| `fileName` | `String` |  |  |
| `fileSize` | `Long` |  |  |

```json
{
  "fileUrl": "string",
  "fileName": "string",
  "fileSize": 0
}
```

### UserProfileDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `fullName` | `String` |  |  |
| `phoneNumber` | `String` |  |  |
| `dateOfBirth` | `String` |  |  |
| `notificationsEnabled` | `boolean` |  |  |

```json
{
  "fullName": "string",
  "phoneNumber": "string",
  "dateOfBirth": "string",
  "notificationsEnabled": false
}
```

### ValidateCouponDto

الحزمة: `InpDTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `couponCode` | `String` |  |  |
| `totalPrice` | `Double` |  |  |
| `serviceOption` | `String` |  |  |
| `hydraulicTruck` | `Boolean` |  |  |

```json
{
  "couponCode": "string",
  "totalPrice": 0.0,
  "serviceOption": "string",
  "hydraulicTruck": false
}
```

### VehicleReceivingUploadResultDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `savedCount` | `int` |  | الصور التي حُفظت في هذه الدفعة |
| `failedCount` | `int` |  | الصور التي فشل حفظها في هذه الدفعة (لا تُحتسب) |
| `sessionImageCount` | `long` |  | إجمالي صور الاستلام المحفوظة فعليًا للطلب (كل الدفعات) |
| `minimumRequired` | `int` |  |  |
| `readyToComplete` | `boolean` |  | اكتملت الصور المطلوبة |
| `staffStatus` | `String` |  | حالة الطلب بعد معالجة الدفعة (NEW أو RECEIVED) |
| `failures` | `List<String> = new ArrayList<>()` |  | سبب فشل كل صورة لم تُحفظ |

```json
{
  "savedCount": 0,
  "failedCount": 0,
  "sessionImageCount": 0,
  "minimumRequired": 0,
  "readyToComplete": false,
  "staffStatus": "string",
  "failures": [
    "string"
  ]
}
```

### VerifyChangePasswordDTO

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `phoneNumber` | `String` | @NotBlank |  |
| `otp` | `String` | @NotBlank |  |
| `newPassword` | `String` | @NotBlank |  |
| `confirmPassword` | `String` | @NotBlank |  |

```json
{
  "phoneNumber": "string",
  "otp": "string",
  "newPassword": "string",
  "confirmPassword": "string"
}
```

### VerifyEmployeeOtpDTO

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `email` | `String` |  |  |
| `otp` | `String` |  |  |

```json
{
  "email": "string",
  "otp": "string"
}
```

### VerifyOtpDTO

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `phoneNumber` | `String` | @NotBlank |  |
| `otp` | `String` | @NotBlank |  |

```json
{
  "phoneNumber": "string",
  "otp": "string"
}
```

### VerifyOtpResponse

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `resetToken` | `String` |  |  |

```json
{
  "resetToken": "string"
}
```

### WalletResponseDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `walletId` | `Integer` |  |  |
| `balance` | `Integer` |  |  |
| `balanceSar` | `Double` |  |  |

```json
{
  "walletId": 0,
  "balance": 0,
  "balanceSar": 0.0
}
```

### WalletTopupRequest

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `amount` | `Integer` | @NotNull @Min(100) | بالهللة |

```json
{
  "amount": 0
}
```

### WalletTransactionResponseDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `amount` | `Integer` |  |  |
| `amountSar` | `Double` |  |  |
| `type` | `String` |  |  |
| `paymentMethod` | `String` |  |  |
| `referenceNumber` | `String` |  |  |
| `description` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "amount": 0,
  "amountSar": 0.0,
  "type": "string",
  "paymentMethod": "string",
  "referenceNumber": "string",
  "description": "string",
  "createdAt": "2026-12-31T10:00:00"
}
```

### WarrantyDetailsDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `warrantyReason` | `WarrantyReason` (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR) |  |  |
| `serviceOption` | `String` |  | نوع الخدمة |
| `description` | `String` |  |  |
| `status` | `WarrantyCustomerStatus` (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED) |  |  |
| `rejectReason` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |
| `customerName` | `String` |  |  |
| `carModelName` | `String` |  |  |
| `carModelNameAr` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `receivingLocation` | `LocationDto` |  |  |
| `receivingDate` | `LocalDate` |  |  |
| `receivingTime` | `LocalTime` |  |  |
| `deliveryLocation` | `LocationDto` |  |  |
| `deliveryDate` | `LocalDate` |  |  |
| `deliveryTime` | `LocalTime` |  |  |
| `canChooseReceivingAppointment` | `boolean` |  |  |
| `canChooseDeliveryAppointment` | `boolean` |  |  |
| `vehicleReceived` | `boolean` |  |  |
| `warrantyDescription` | `String` |  |  |
| `images` | `List<WarrantyImageResponseDto>` |  |  |
| `timeline` | `List<CustomerWarrantyStatusHistoryDto>` |  |  |

```json
{
  "id": 0,
  "requestId": 0,
  "orderNumber": "string",
  "warrantyReason": "PREVIOUS_PROBLEM_RETURNED",
  "serviceOption": "string",
  "description": "string",
  "status": "SUBMITTED",
  "rejectReason": "string",
  "createdAt": "2026-12-31T10:00:00",
  "customerName": "string",
  "carModelName": "string",
  "carModelNameAr": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "receivingLocation": {
    "id": 0,
    "lat": 0.0,
    "lng": 0.0,
    "address": "string",
    "title": "string"
  },
  "receivingDate": "2026-12-31",
  "receivingTime": "10:00:00",
  "deliveryLocation": {
    "id": 0,
    "lat": 0.0,
    "lng": 0.0,
    "address": "string",
    "title": "string"
  },
  "deliveryDate": "2026-12-31",
  "deliveryTime": "10:00:00",
  "canChooseReceivingAppointment": false,
  "canChooseDeliveryAppointment": false,
  "vehicleReceived": false,
  "warrantyDescription": "string",
  "images": [
    {
      "id": 0,
      "imageUrl": "string",
      "type": "string"
    }
  ],
  "timeline": [
    {
      "status": "SUBMITTED",
      "changedAt": "2026-12-31T10:00:00"
    }
  ]
}
```

### WarrantyImageResponseDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `imageUrl` | `String` |  |  |
| `type` | `String` |  |  |

```json
{
  "id": 0,
  "imageUrl": "string",
  "type": "string"
}
```

### WarrantyRequestDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `warrantyReason` | `WarrantyReason` (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR) |  |  |
| `description` | `String` |  |  |

```json
{
  "warrantyReason": "PREVIOUS_PROBLEM_RETURNED",
  "description": "string"
}
```

### WarrantyRequestSummaryDto

الحزمة: `DTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `requestId` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `plateNumberArabic` | `String` |  |  |
| `plateNumberEnglish` | `String` |  |  |
| `serviceType` | `String` |  |  |
| `problemDescription` | `String` |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "requestId": 0,
  "orderNumber": "string",
  "plateNumberArabic": "string",
  "plateNumberEnglish": "string",
  "serviceType": "string",
  "problemDescription": "string",
  "createdAt": "2026-12-31T10:00:00"
}
```

### WarrantyResponseDto

الحزمة: `DTO` · مستخدم مباشرة في Endpoint واحد على الأقل

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `id` | `Integer` |  |  |
| `orderNumber` | `String` |  |  |
| `warrantyReason` | `WarrantyReason` (PREVIOUS_PROBLEM_RETURNED, REPAIRED_PART_PROBLEM, ELECTRONIC_INSPECTION_SERVICE, OTHER_RELATED_TO_PREVIOUS_REPAIR) |  |  |
| `warrantyEligibility` | `WarrantyEligibilityStatus` (PENDING_REVIEW, NOT_COVERED, COVERED) |  |  |
| `customerStatus` | `WarrantyCustomerStatus` (SUBMITTED, UNDER_REVIEW, WARRANTY_APPROVED, WAITING_FOR_PICKUP_INFO, VEHICLE_RECEIVED, VEHICLE_READY, DELIVERED, REJECTED) |  |  |
| `createdAt` | `LocalDateTime` |  |  |

```json
{
  "id": 0,
  "orderNumber": "string",
  "warrantyReason": "PREVIOUS_PROBLEM_RETURNED",
  "warrantyEligibility": "PENDING_REVIEW",
  "customerStatus": "SUBMITTED",
  "createdAt": "2026-12-31T10:00:00"
}
```

### WorkingHoursResponseDto

الحزمة: `OutDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `availableTimes` | `List<String>` |  |  |
| `supportedCities` | `List<String>` |  |  |
| `workingDays` | `String` |  |  |
| `note` | `String` |  |  |

```json
{
  "availableTimes": [
    "string"
  ],
  "supportedCities": [
    "string"
  ],
  "workingDays": "string",
  "note": "string"
}
```

### previewDto

الحزمة: `InpDTO`

| الحقل | النوع | قيود | ملاحظة من الكود |
|---|---|---|---|
| `carId` | `Integer` |  |  |
| `serviceOption` | `String` | @NotBlank() |  |
| `hydraulicTruck` | `boolean` |  |  |

```json
{
  "carId": 0,
  "serviceOption": "string",
  "hydraulicTruck": false
}
```

