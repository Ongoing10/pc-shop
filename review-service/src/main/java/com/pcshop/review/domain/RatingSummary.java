package com.pcshop.review.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Thống kê sao của một sản phẩm từ các review ĐÃ DUYỆT (value object): trung bình làm tròn 2 chữ số,
 * số lượt, phân bố đủ 1–5 sao (0 nếu không có).
 */
public record RatingSummary(double average, long count, Map<Integer, Long> distribution) {

    /** @param countByStar số review theo số sao */
    public static RatingSummary of(Map<Integer, Long> countByStar) {
        Map<Integer, Long> distribution = new LinkedHashMap<>();
        for (int star = 1; star <= 5; star++) {
            distribution.put(star, 0L);
        }
        long count = 0;
        long sum = 0;
        for (Map.Entry<Integer, Long> e : countByStar.entrySet()) {
            distribution.merge(e.getKey(), e.getValue(), Long::sum);
            count += e.getValue();
            sum += (long) e.getKey() * e.getValue();
        }
        double avg = count == 0 ? 0 : BigDecimal.valueOf((double) sum / count).setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
        return new RatingSummary(avg, count, distribution);
    }
}
