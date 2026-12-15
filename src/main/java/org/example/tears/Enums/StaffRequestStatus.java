package org.example.tears.Enums;

// ترتيب القيم هنا ليس ترتيب المسار؛ لا تستخدم ordinal() للمقارنة، بل flowPosition().
// (القيم مخزّنة نصًا، فلا يُغيَّر ترتيبها حتى لا يتأثر أي شيء قائم.)
public enum StaffRequestStatus {
        NEW,                    // جديد (وصل للمهندس بعد الدفع)
        RECEIVED,               // تم استلام السيارة
        INSPECTION_IN_PROGRESS, // جاري الفحص
        TESTING,                // قيد التجربة (بعد الإصلاح)
        PARTS_REGISTERING,      // جاري تسجيل القطع
        PRICING,                // جاري التسعير
        REPORT_WRITING,         // إرفاق التقرير (تقرير التسعير)
        PURCHASING,             // جاري شراء القطع (بعد موافقة العميل ودفعه)
        REPAIRING,              // جاري الإصلاح
        DELIVERY_IN_PROGRESS,   // جاهز للتسليم
        DELIVERED;              // تم التسليم

        /**
         * موضع الحالة في مسار الطلب الفعلي:
         * جديد ← استلام ← فحص ← تسجيل القطع ← تسعير ← إرفاق التقرير ← شراء ← إصلاح ← تجربة ← جاهز للتسليم ← تم التسليم
         */
        public int flowPosition() {
                return switch (this) {
                        case NEW -> 0;
                        case RECEIVED -> 1;
                        case INSPECTION_IN_PROGRESS -> 2;
                        case PARTS_REGISTERING -> 3;
                        case PRICING -> 4;
                        case REPORT_WRITING -> 5;
                        case PURCHASING -> 6;
                        case REPAIRING -> 7;
                        case TESTING -> 8;
                        case DELIVERY_IN_PROGRESS -> 9;
                        case DELIVERED -> 10;
                };
        }

        /** وصل الطلب إلى هذه المرحلة أو تجاوزها في المسار. */
        public boolean reached(StaffRequestStatus stage) {
                return flowPosition() >= stage.flowPosition();
        }

        /** تجاوز الطلب هذه المرحلة. */
        public boolean passed(StaffRequestStatus stage) {
                return flowPosition() > stage.flowPosition();
        }
}
