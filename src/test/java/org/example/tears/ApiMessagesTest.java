package org.example.tears;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.example.tears.Advise.AdviseController;
import org.example.tears.Advise.ApiMessageResponseAdvice;
import org.example.tears.Api.ApiErrorWriter;
import org.example.tears.Api.ApiException;
import org.example.tears.Api.ApiMessage;
import org.example.tears.Api.ApiMessageCatalog;
import org.example.tears.Api.ApiResponse;
import org.example.tears.DTO.CouponCalculationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * توحيد رسائل API: نفس الشكل وأكواد HTTP، مع messageKey و messageAr و messageEn،
 * و message بلغة الطلب (العربية افتراضيًا)، دون كشف تفاصيل تقنية.
 */
class ApiMessagesTest {

    private MockMvc mvc;

    @RestController
    static class ProbeController {

        @GetMapping("/probe/ok")
        ApiResponse ok() {
            return new ApiResponse(true, "تم جلب الرسائل");
        }

        @GetMapping("/probe/api-error")
        ApiResponse apiError() {
            throw new ApiException("الطلب غير موجود");
        }

        @GetMapping("/probe/forbidden")
        ApiResponse forbidden() {
            throw new ApiException("غير مصرح لك بالدخول لهذه المحادثة", 403);
        }

        @GetMapping("/probe/boom")
        ApiResponse boom() {
            throw new RuntimeException("could not execute statement; SQL [select * from users] secret-token");
        }

        @GetMapping("/probe/npe")
        ApiResponse npe() {
            throw new NullPointerException("Cannot invoke \"User.getId()\" because \"user\" is null");
        }

        @GetMapping("/probe/enum")
        ApiResponse badEnum() {
            throw new IllegalArgumentException("No enum constant org.example.tears.Enums.PaymentMethod.CASH");
        }

        @GetMapping("/probe/known-illegal")
        ApiResponse knownIllegal() {
            throw new IllegalArgumentException("الطلب غير موجود");
        }

        @GetMapping("/probe/param")
        ApiResponse param(@RequestParam Integer amount) {
            return new ApiResponse(true, "تم جلب الرسائل", amount);
        }

        @PostMapping("/probe/valid")
        ApiResponse valid(@Valid @RequestBody Body body) {
            return new ApiResponse(true, "تم جلب الرسائل");
        }

        @GetMapping("/probe/calc")
        CouponCalculationResponse calc() {
            return new CouponCalculationResponse(true, "تم تطبيق الخصم", 100.0, 13.04, 86.96, 10.0, 90.0);
        }

        @GetMapping("/probe/data-message")
        ApiResponse dataMessage() {
            return new ApiResponse(true,
                    new CouponCalculationResponse(false, "رصيد المحفظة غير كافي", 0.0, 0.0, 0.0, 0.0, 0.0));
        }
    }

    @Data
    static class Body {
        @NotBlank(message = "الطلب غير موجود")
        private String code;

        @NotNull
        private Integer amount;
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new AdviseController(), new ApiMessageResponseAdvice())
                .defaultRequest(get("/").accept(MediaType.APPLICATION_JSON))
                .build();
    }

    // ================= النجاح =================

    @Test
    void successMessageIsArabicByDefaultWithKeyAndBothTranslations() throws Exception {
        mvc.perform(get("/probe/ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("تم جلب الرسائل"))
                .andExpect(jsonPath("$.messageKey").value("MESSAGES_RETRIEVED"))
                .andExpect(jsonPath("$.messageAr").value("تم جلب الرسائل"))
                .andExpect(jsonPath("$.messageEn").value("Messages retrieved"));
    }

    @Test
    void acceptLanguageEnglishSwitchesMessageOnly() throws Exception {
        mvc.perform(get("/probe/ok").header("Accept-Language", "en-US,en;q=0.9"))
                .andExpect(jsonPath("$.message").value("Messages retrieved"))
                .andExpect(jsonPath("$.messageAr").value("تم جلب الرسائل"));
        mvc.perform(get("/probe/ok").param("lang", "en"))
                .andExpect(jsonPath("$.message").value("Messages retrieved"));
        // لغة غير مدعومة = العربية
        mvc.perform(get("/probe/ok").header("Accept-Language", "fr-FR"))
                .andExpect(jsonPath("$.message").value("تم جلب الرسائل"));
    }

    // ================= الأخطاء =================

    @Test
    void apiExceptionKeepsStatusAndShapeWithTranslations() throws Exception {
        mvc.perform(get("/probe/api-error"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("الطلب غير موجود"))
                .andExpect(jsonPath("$.messageKey").value("REQUEST_NOT_FOUND"))
                .andExpect(jsonPath("$.messageEn").value("Request not found"));
        mvc.perform(get("/probe/forbidden").header("Accept-Language", "en"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You are not authorized to access this conversation"));
    }

    @Test
    void unexpectedErrorsNeverLeakTechnicalDetails() throws Exception {
        mvc.perform(get("/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.messageKey").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("حدث خطأ غير متوقع، يرجى المحاولة لاحقًا"))
                .andExpect(content().string(not(containsString("SQL"))))
                .andExpect(content().string(not(containsString("secret"))));
        mvc.perform(get("/probe/npe"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("getId"))));
    }

    @Test
    void technicalIllegalArgumentIsHiddenButBusinessMessageIsKept() throws Exception {
        mvc.perform(get("/probe/enum"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageKey").value("INVALID_DATA"))
                .andExpect(content().string(not(containsString("enum"))));
        mvc.perform(get("/probe/known-illegal"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageKey").value("REQUEST_NOT_FOUND"));
    }

    @Test
    void validationErrorsAreLocalizedPerField() throws Exception {
        mvc.perform(post("/probe/valid").contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.messageKey").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.code").value("الطلب غير موجود"))
                .andExpect(jsonPath("$.errors.amount").value("هذا الحقل مطلوب"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='amount')].messageKey").value("FIELD_REQUIRED"));
        mvc.perform(post("/probe/valid").contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"\"}")
                        .header("Accept-Language", "en"))
                .andExpect(jsonPath("$.message").value("Validation Error"))
                .andExpect(jsonPath("$.errors.amount").value("This field is required"))
                .andExpect(jsonPath("$.errors.code").value("Request not found"));
    }

    @Test
    void malformedRequestsGetCleanKeyedErrors() throws Exception {
        mvc.perform(post("/probe/valid").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageKey").value("INVALID_REQUEST_BODY"));
        mvc.perform(get("/probe/param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageKey").value("MISSING_PARAMETER"))
                .andExpect(jsonPath("$.messageAr").value("المعامل المطلوب غير موجود: amount"));
        mvc.perform(get("/probe/param").param("amount", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageKey").value("INVALID_PARAMETER_TYPE"));
        mvc.perform(post("/probe/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.messageKey").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void messagesInsideDtosAreLocalizedToo() throws Exception {
        mvc.perform(get("/probe/calc").header("Accept-Language", "en"))
                .andExpect(jsonPath("$.couponValid").value(true))
                .andExpect(jsonPath("$.finalPrice").value(90.0))
                .andExpect(jsonPath("$.message").value("Discount applied"))
                .andExpect(jsonPath("$.messageKey").value("COUPON_DISCOUNT_APPLIED"));
        mvc.perform(get("/probe/data-message"))
                .andExpect(jsonPath("$.data.message").value("رصيد المحفظة غير كافي"))
                .andExpect(jsonPath("$.data.messageEn").value("Insufficient wallet balance"));
    }

    // ================= أخطاء طبقة الأمان =================

    @Test
    void securityErrorsKeepErrorFieldAndAddLocalizedMessage() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "en");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ApiErrorWriter.write(request, response, 401, "UNAUTHENTICATED");
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(401, response.getStatus());
        assertTrue(body.contains("\"error\":\"UNAUTHENTICATED\""));
        assertTrue(body.contains("\"message\":\"You must log in\""));
        assertTrue(body.contains("\"messageAr\":\"يجب تسجيل الدخول\""));

        MockHttpServletResponse arabic = new MockHttpServletResponse();
        ApiErrorWriter.write(new MockHttpServletRequest(), arabic, 403, "ACCESS_DENIED");
        assertTrue(arabic.getContentAsString(StandardCharsets.UTF_8)
                .contains("\"message\":\"ليس لديك صلاحية لتنفيذ هذه العملية\""));
    }

    // ================= الكتالوج =================

    @Test
    void dynamicMessagesAreTranslatedWithTheirValues() {
        ApiMessage message = ApiMessageCatalog.resolve("فشل حفظ الملف: invoice.pdf");
        assertEquals("FAILED_TO_SAVE_FILE", message.key());
        assertEquals("Failed to save the file: invoice.pdf", message.en());
        assertEquals(message, ApiMessageCatalog.resolve("❌ فشل حفظ الملف: invoice.pdf"));
    }

    @Test
    void unknownTextGetsAStableKeyWithoutLosingIt() {
        ApiMessage first = ApiMessageCatalog.resolve("نص جديد غير مسجل");
        assertTrue(first.key().startsWith("UNMAPPED_"));
        assertEquals("نص جديد غير مسجل", first.ar());
        assertEquals(first.key(), ApiMessageCatalog.resolve("نص جديد غير مسجل").key());
        assertFalse(ApiMessageCatalog.isKnown("نص جديد غير مسجل"));
    }

    /** كل رسالة ثابتة في ApiException و ApiResponse لها ترجمة في الكتالوج (يمنع رجوع رسائل بلا ترجمة). */
    @Test
    void everyLiteralUserMessageInTheCodeIsInTheCatalog() throws IOException {
        Pattern literal = Pattern.compile(
                "new (?:ApiException|ApiResponse)\\(\\s*(?:(?:true|false)\\s*,\\s*)?\"((?:[^\"\\\\]|\\\\.)*)\"\\s*[,)]");
        List<String> missing = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher m = literal.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (m.find()) {
                    String text = m.group(1).replace("\\n", "\n").replace("\\\"", "\"");
                    if (!text.isBlank() && !ApiMessageCatalog.isKnown(text)) {
                        missing.add(file.getFileName() + ": " + text);
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "رسائل بلا ترجمة في api-messages.tsv:\n" + String.join("\n", missing));
    }
}
