package com.dgsw.rental.notice;

import java.time.OffsetDateTime;

/** tag: 공지, 안내, 점검 */
public record NoticeResponse(Long id, String tag, String title, String body, OffsetDateTime createdAt) {
}
