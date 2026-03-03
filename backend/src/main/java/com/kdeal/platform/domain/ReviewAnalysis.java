package com.kdeal.platform.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "review_analysis")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class ReviewAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    // ── 배송 (리뷰 수집 실패 시 null) ────────────────────────────
    @Column
    private Integer deliveryPositive;

    @Column
    private Integer deliveryNegative;

    // ── 품질 ──────────────────────────────────────────────────────
    @Column
    private Integer qualityPositive;

    @Column
    private Integer qualityNegative;

    // ── 가격 ──────────────────────────────────────────────────────
    @Column
    private Integer pricePositive;

    @Column
    private Integer priceNegative;

    // ── 리뷰 수집 메타 ─────────────────────────────────────────────
    @Column
    private Integer reviewCount;

    @Column(length = 500)
    private String reviewFailReason;   // 수집 실패 이유 (성공 시 null)
}
