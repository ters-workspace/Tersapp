package org.example.tears.Service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * يربط خطوتي دخول الموظف: لا يصدر employee/verify توكنًا إلا لمستخدم اجتاز خطوة البريد وكلمة المرور
 * (employee/login) خلال مدة قصيرة. التخزين في الذاكرة (بلا جداول جديدة) والتحدي يُستهلك مرة واحدة.
 * ملاحظة: مع تشغيل أكثر من نسخة من الخادم يجب أن تصل الخطوتان لنفس النسخة (أو نقل التخزين لمكان مشترك).
 */
@Component
public class EmployeeLoginChallengeService {

    public static final Duration VALIDITY = Duration.ofMinutes(5);

    private final Map<Integer, Instant> pending = new ConcurrentHashMap<>();
    private final Clock clock;

    public EmployeeLoginChallengeService() {
        this(Clock.systemUTC());
    }

    EmployeeLoginChallengeService(Clock clock) {
        this.clock = clock;
    }

    /** يُستدعى بعد نجاح التحقق من البريد وكلمة المرور. */
    public void issue(Integer userId) {
        if (userId == null) {
            return;
        }
        purgeExpired();
        pending.put(userId, clock.instant().plus(VALIDITY));
    }

    /** هل يوجد تحدٍّ صالح لهذا المستخدم (دون استهلاكه). */
    public boolean hasValid(Integer userId) {
        if (userId == null) {
            return false;
        }
        Instant expiry = pending.get(userId);
        if (expiry == null) {
            return false;
        }
        if (!clock.instant().isBefore(expiry)) {
            pending.remove(userId, expiry);
            return false;
        }
        return true;
    }

    /** يستهلك التحدي بعد إصدار التوكن (لا يُعاد استخدامه). */
    public void consume(Integer userId) {
        if (userId != null) {
            pending.remove(userId);
        }
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        pending.entrySet().removeIf(e -> !now.isBefore(e.getValue()));
    }
}
