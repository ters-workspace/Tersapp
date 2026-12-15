package org.example.tears.Controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiResponse;
import org.example.tears.Model.User;
import org.example.tears.Service.AuthService;
import org.example.tears.Service.InvoiceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * قراءة فواتير الشراء والإصلاح. الصلاحية في InvoiceService/InvoiceAccessPolicy
 * (رافع الفاتورة، ADMIN، وأدوار الاطلاع المستقبلية مثل المالية)، والملفات خارج /uploads العام.
 */
@RestController
@RequestMapping("/api/v1/tears/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final AuthService authService;

    @GetMapping("/request/{requestId}")
    public ApiResponse listForRequest(@PathVariable Integer requestId, HttpServletRequest request) {
        User user = authService.getAuthenticatedUser(request);
        return new ApiResponse(true, "تم جلب الفواتير", invoiceService.listForRequest(requestId, user));
    }

    @GetMapping("/{invoiceId}")
    public ApiResponse get(@PathVariable Integer invoiceId, HttpServletRequest request) {
        User user = authService.getAuthenticatedUser(request);
        return new ApiResponse(true, "تم جلب الفاتورة", invoiceService.get(invoiceId, user));
    }

    @GetMapping("/{invoiceId}/download")
    public ResponseEntity<byte[]> download(@PathVariable Integer invoiceId, HttpServletRequest request) {
        User user = authService.getAuthenticatedUser(request);
        return invoiceService.download(invoiceId, user);
    }
}
