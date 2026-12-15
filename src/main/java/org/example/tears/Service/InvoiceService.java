package org.example.tears.Service;

import lombok.RequiredArgsConstructor;
import org.example.tears.Api.ApiException;
import org.example.tears.DTO.InvoiceDto;
import org.example.tears.Model.RequestInvoice;
import org.example.tears.Model.User;
import org.example.tears.Repository.RequestInvoiceRepository;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/** كل قراءة لبيانات الفواتير أو ملفاتها تمر من هنا وتخضع لـ InvoiceAccessPolicy. */
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final RequestInvoiceRepository invoiceRepo;
    private final InvoiceAccessPolicy accessPolicy;
    private final InvoiceFileStorage storage;

    /** فواتير الطلب التي يحق للمستخدم الاطلاع عليها فقط. */
    @Transactional(readOnly = true)
    public List<InvoiceDto> listForRequest(Integer requestId, User user) {
        if (!accessPolicy.mayViewAny(user)) {
            throw new ApiException(NOT_ALLOWED, 403);
        }
        return invoiceRepo.findByRequest_IdOrderByUploadedAtAscIdAsc(requestId).stream()
                .filter(invoice -> accessPolicy.canView(user, invoice))
                .map(RepairFlowService::toInvoiceDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDto get(Integer invoiceId, User user) {
        return RepairFlowService.toInvoiceDto(authorized(invoiceId, user));
    }

    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> download(Integer invoiceId, User user) {
        RequestInvoice invoice = authorized(invoiceId, user);
        byte[] bytes = storage.load(invoice.getStorageKey());
        String filename = invoice.getOriginalName() == null
                ? "invoice-" + invoice.getId()
                : invoice.getOriginalName();
        return ResponseEntity.ok()
                .contentType(invoice.getContentType() == null
                        ? MediaType.APPLICATION_OCTET_STREAM
                        : MediaType.parseMediaType(invoice.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(filename, StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(bytes);
    }

    /**
     * الصلاحية قبل الوجود: من لا يحق له رؤية أي فاتورة يُرفض قبل البحث، ومن لا يحق له رؤية فاتورة
     * بعينها يحصل على نفس الرد سواء كانت موجودة أم لا، فلا يمكن استنتاج أرقام الفواتير الموجودة.
     * الإدارة وحدها تحصل على 404 للفاتورة غير الموجودة.
     */
    private RequestInvoice authorized(Integer invoiceId, User user) {
        if (!accessPolicy.mayViewAny(user)) {
            throw new ApiException(NOT_ALLOWED, 403);
        }
        Optional<RequestInvoice> invoice = invoiceRepo.findById(invoiceId);
        if (invoice.isPresent() && accessPolicy.canView(user, invoice.get())) {
            return invoice.get();
        }
        if (invoice.isEmpty() && accessPolicy.isAdmin(user)) {
            throw new ApiException("الفاتورة غير موجودة", 404);
        }
        throw new ApiException(NOT_ALLOWED, 403);
    }

    static final String NOT_ALLOWED = "غير مصرح لك بالاطلاع على هذه الفاتورة";
}
