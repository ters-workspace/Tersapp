# رفع الملفات والصور

> **المصادر:**
> - `Service/FileStorageService.java`، `Config/WepConfig.java`
> - `Service/VehicleReceivingImageService.java`، `Service/WarrantyService.java`، `Service/CarMapper.java`، `Service/ChatService.java`
> - `Service/InvoiceFileStorage.java`، `Security/InvoiceAccessPolicy.java`
> - `application.properties` (`spring.servlet.multipart.*`)

## 1. قواعد عامة

| البند | القيمة |
|---|---|
| نوع الطلب | `multipart/form-data` |
| حد الملف الواحد | **10MB** (`max-file-size`) |
| حد الطلب كاملًا | **60MB** (`max-request-size`) |
| تجاوز الحد | `413` مع `messageKey=FILE_TOO_LARGE` |
| أسماء الملفات المحفوظة | `UUID` + الامتداد الأصلي. الاسم الأصلي لا يُحفظ، إلا في الفواتير والدردشة |
| التخزين العام | مجلد `uploads/{folder}/` على قرص الخادم، ويُخدم **علنًا بلا توكن** عبر `/uploads/**` |
| التخزين الخاص | `private-uploads/` (الإعداد `tears.private-storage.dir`) للفواتير فقط، ويُقرأ عبر API بصلاحية |

> ⚠️ **الرابط المُعاد ثابت على خادم الإنتاج:** `FileStorageService.saveFile` يعيد دائمًا رابطًا بالصيغة `https://tersapp-production.up.railway.app/uploads/{folder}/{file}`، أيًا كانت البيئة.
> - في البيئة المحلية أو بيئة الاختبار، يُحفظ الملف محليًا بينما يشير الرابط إلى خادم الإنتاج، فلا تظهر الصورة.
> - **المطلوب من الـ Backend:** جعل العنوان قابلًا للإعداد، أو إعادة مسار نسبي.
> - **حل مؤقت في الواجهة:** استخرج الجزء بعد `/uploads/`، وركّبه على `baseUrl` الحالي.

> ⚠️ **الخصوصية:** كل ما في `uploads/` عام لمن يعرف الرابط، وهذا يشمل صور الاستمارة وفيها بيانات المالك. الأسماء عشوائية (UUID)، فلا يمكن تخمينها، لكن الرابط إن تسرّب يفتح الملف بلا مصادقة.

## 2. جدول الرفع

| الاستخدام | Endpoint | الحقل (part) | المجلد | الأنواع | العدد | من |
|---|---|---|---|---|---|---|
| تسجيل سيارة تلقائيًا (OCR للاستمارة) | `POST /api/v1/tears/cars/register/auto?mileage=` | `formImage` | `forms` | غير مُتحقق في الكود؛ أرسل صورة | 1 | CUSTOMER |
| تسجيل سيارة يدويًا | `POST /api/v1/tears/cars/register/manual?carYear=&plateNumberArabic=&plateNumberEnglish=&mileage=&brandId=&modelId=` | `formImage` (اختياري) | `forms` | غير مُتحقق | 1 | CUSTOMER |
| استخراج اسم المالك من الاستمارة | `POST /api/v1/tears/cars/extract-owner` | `formImage` | لا يُحفظ | — | 1 | CUSTOMER |
| قراءة الاستمارة (OCR/OpenAI) | `POST /api/vehicles/extract-istimara` | `file` | لا يُحفظ | صورة | 1 | أي مستخدم مسجّل |
| صور استلام السيارة | `POST /api/v1/tears/employee/requests/{id}/receive/images` (تدريجي) أو `POST .../receive` (دفعة) | `images` (متعدد) | `receipts` | `image/*` فقط، ≤ 10MB لكل صورة | **5 إلزامية + حتى 5 إضافية = 10 كحد أقصى** | EMPLOYEE (الفني المسند) |
| حذف صورة استلام | `DELETE /api/v1/tears/employee/requests/{id}/receive/images/{imageId}` | — | — | — | — | EMPLOYEE |
| صور طلب الضمان | `POST /api/v1/tears/customer/requests/{requestId}/warranty` | `dto` (نص JSON) + `images` (متعدد، اختياري) | `warranty` | `image/*` فقط | **غير مؤكد** وجود حد للعدد؛ للتحقق: `WarrantyService:300-340` | CUSTOMER |
| صور استلام سيارة الضمان | `POST /api/v1/tears/employee/requests/warranty/{warrantyId}/receive` | `images` | `warranty` | `image/*` | **غير مؤكد** | EMPLOYEE |
| ملفات الدردشة | `POST /api/v1/chat/upload` | `file` | `chat` | ⚠️ **لا يوجد فحص نوع** (أي ملف) | 1 | أطراف الدردشة |
| فاتورة شراء | `POST /api/v1/tears/pricing/requests/{requestId}/purchase/invoices?note=` | `file` | خاص | PDF، JPEG، PNG، WEBP، ≤ 10MB | 1 لكل طلب رفع | EMPLOYEE (PRICING) |
| فاتورة إصلاح | `POST /api/v1/tears/employee/requests/{id}/repair-invoices?note=` | `file` | خاص | PDF، JPEG، PNG، WEBP، ≤ 10MB | 1 لكل طلب رفع | EMPLOYEE (TECHNICIAN) |

**ملاحظة أمنية:** `ConfigurationSecurity` يضع `/extract-istimara/**` في القائمة العامة، لكن الـ Endpoint الفعلي `/api/vehicles/extract-istimara`، فهو **يتطلب توكن**. القاعدة العامة لا تنطبق عليه.

## 3. أمثلة

### صور الاستلام (الفني)

```http
POST /api/v1/tears/employee/requests/15/receive/images
Authorization: Bearer <accessToken>
Content-Type: multipart/form-data; boundary=----X

------X
Content-Disposition: form-data; name="images"; filename="front.jpg"
Content-Type: image/jpeg

<binary>
------X
Content-Disposition: form-data; name="images"; filename="back.jpg"
Content-Type: image/jpeg

<binary>
------X--
```

**سلوك الاستلام:**
- عند وصول عدد الصور المحفوظة إلى 5، تتحول الحالة تلقائيًا إلى `RECEIVED`.
- بعد ذلك يُسمح بحتى 5 صور إضافية.
- بعد الحد الأقصى يعود خطأ برسالة «تم الوصول للحد الأقصى للصور…».

### طلب ضمان (العميل)

الجزء `dto` نص JSON، وليس ملفًا:

```
dto    = {"warrantyReason":"PREVIOUS_PROBLEM_RETURNED","description":"عاد الصوت في المكابح"}
images = <file1>, <file2>
```

**غير مؤكد:** هل يلزم `Content-Type: application/json` للجزء `dto`؟ الـ Controller يستقبله `String` ويحوّله داخليًا، فإرساله نصًا عاديًا يكفي على الأرجح. للتحقق: `CustomerRequestController.createWarranty`.

### تسجيل سيارة يدويًا

```http
POST /api/v1/tears/cars/register/manual?carYear=2022&plateNumberArabic=أ ب ج 1234&mileage=40000&brandId=3&modelId=17
Content-Type: multipart/form-data
formImage=<file اختياري>
```

**ترميز المعاملات:** القيم تُرسل كـ Query Parameters، وليست أجزاء في الـ multipart، فرمّز النص العربي في الرابط (URL-encode).

## 4. عرض الصور والتنزيل

| المحتوى | كيف يُعرض |
|---|---|
| صور الاستلام للعميل | `GET /api/v1/tears/service-request/{id}/received-image`، ويعيد روابط |
| صور الاستلام للموظف | ضمن تفاصيل الطلب |
| صورة الاستمارة | `formImagePath` في بيانات السيارة |
| ملفات الدردشة | `fileUrl` في الرسالة |
| الفواتير | `GET /api/v1/tears/invoices/{invoiceId}/download` مع `Authorization`. الملف ثنائي؛ احفظه أو اعرضه حسب `Content-Type` |
| تقارير PDF | `GET /customer/requests/reports/{reportId}/download` (العميل)، و`GET /admin/requests/{requestId}/reports/{reportId}/download` (الأدمن)، و`GET /pricing/requests/{requestId}/download_report` (التسعير) |

الملفات العامة (صور الاستلام والاستمارة والضمان والدردشة) تُعرض مباشرة من روابطها.
