package org.example.tears;

import org.example.tears.Model.CarServiceRequest;
import org.example.tears.Model.RequestReport;
import org.example.tears.Repository.RequestReportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real query against the in-memory H2 schema (test profile): the "was a report sent?" check
 * must work for 0, 1 and several sent reports, and must not depend on unsent drafts.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RequestReportSentQueryTest {

    @Autowired TestEntityManager em;
    @Autowired RequestReportRepository reportRepo;

    private CarServiceRequest newRequest() {
        return em.persistAndFlush(new CarServiceRequest());
    }

    private void report(CarServiceRequest request, int version, boolean sent, boolean latest) {
        RequestReport r = new RequestReport();
        r.setRequest(request);
        r.setVersion(version);
        r.setSent(sent);
        r.setLatest(latest);
        r.setCreatedAt(LocalDateTime.of(2026, 1, 1, 10, 0).plusDays(version));
        em.persistAndFlush(r);
    }

    @Test
    void noReports() {
        CarServiceRequest request = newRequest();
        assertFalse(reportRepo.existsByRequest_IdAndSentTrue(request.getId()));
    }

    @Test
    void onlyUnsentDraft() {
        CarServiceRequest request = newRequest();
        report(request, 1, false, true);
        assertFalse(reportRepo.existsByRequest_IdAndSentTrue(request.getId()));
    }

    @Test
    void oneSentReport() {
        CarServiceRequest request = newRequest();
        report(request, 1, true, false);
        report(request, 2, false, true);
        assertTrue(reportRepo.existsByRequest_IdAndSentTrue(request.getId()));
    }

    @Test
    void severalSentReports_likeRequest9() {
        CarServiceRequest request = newRequest();
        report(request, 1, false, false);
        report(request, 2, true, false);
        report(request, 3, true, false);
        report(request, 4, true, false);
        report(request, 5, false, true);
        assertTrue(reportRepo.existsByRequest_IdAndSentTrue(request.getId()));
        // picking one sent report stays possible and deterministic: the highest sent version
        assertEquals(4, reportRepo.findTopByRequest_IdAndSentTrueOrderByVersionDesc(request.getId())
                .orElseThrow().getVersion());
    }

    @Test
    void otherRequestsReportsDoNotCount() {
        CarServiceRequest sentOne = newRequest();
        report(sentOne, 1, true, true);
        CarServiceRequest other = newRequest();
        assertFalse(reportRepo.existsByRequest_IdAndSentTrue(other.getId()));
    }
}
