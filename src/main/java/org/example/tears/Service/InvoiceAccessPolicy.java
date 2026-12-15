package org.example.tears.Service;

import org.example.tears.Enums.EmployeeRole;
import org.example.tears.Enums.UserRole;
import org.example.tears.Model.Employee;
import org.example.tears.Model.RequestInvoice;
import org.example.tears.Model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * من يحق له الاطلاع على فواتير الشراء والإصلاح (البيانات والملف):
 * - الموظف الذي رفع الفاتورة.
 * - ADMIN.
 * - أدوار موظفين إضافية مسموح لها بالاطلاع على كل الفواتير (مثل موظف المالية مستقبلًا):
 *   تُضاف القيمة إلى EmployeeRole ثم تُذكر في الخاصية tears.invoices.viewer-employee-roles
 *   (مثال: FINANCE) دون أي تعديل آخر. القيمة الافتراضية فارغة: لا أحد غير الرافع والإدارة.
 * كل مسارات قراءة الفاتورة تمر عبر canView (لا يوجد رابط عام للملف).
 */
@Component
public class InvoiceAccessPolicy {

    private final Set<EmployeeRole> allInvoicesViewerRoles;

    public InvoiceAccessPolicy(@Value("${tears.invoices.viewer-employee-roles:}") String viewerRoles) {
        this.allInvoicesViewerRoles = parse(viewerRoles);
    }

    static Set<EmployeeRole> parse(String value) {
        Set<EmployeeRole> roles = EnumSet.noneOf(EmployeeRole.class);
        if (value == null || value.isBlank()) {
            return roles;
        }
        Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .forEach(name -> {
                    EmployeeRole role = EmployeeRole.valueOf(name.toUpperCase());
                    // أدوار سير العمل لا تُمنح الاطلاع على كل الفواتير
                    if (role == EmployeeRole.TECHNICIAN || role == EmployeeRole.PRICING
                            || role == EmployeeRole.SUPPORT) {
                        throw new IllegalArgumentException(
                                "tears.invoices.viewer-employee-roles لا يقبل الدور " + role);
                    }
                    roles.add(role);
                });
        return roles;
    }

    /** هل يمكن أن يرى المستخدم أي فاتورة أصلًا؟ (الإدارة أو موظف). العميل وغير المسجّل: لا. */
    public boolean mayViewAny(User user) {
        if (user == null) {
            return false;
        }
        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }
        return user.getEmployee() != null && user.getEmployee().getId() != null;
    }

    public boolean isAdmin(User user) {
        return user != null && user.getRole() == UserRole.ADMIN;
    }

    public boolean canView(User user, RequestInvoice invoice) {
        if (user == null || invoice == null) {
            return false;
        }
        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }
        Employee employee = user.getEmployee();
        if (employee == null || employee.getId() == null) {
            return false;
        }
        if (invoice.getUploadedBy() != null && employee.getId().equals(invoice.getUploadedBy().getId())) {
            return true;
        }
        return employee.getEmployeeRole() != null && allInvoicesViewerRoles.contains(employee.getEmployeeRole());
    }
}
