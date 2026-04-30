package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "activity_occurrence_stock_log", indexes = {
        @Index(name = "idx_activity_occurrence_stock_log_occurrence", columnList = "occurrenceId,createdAt"),
        @Index(name = "idx_activity_occurrence_stock_log_booking", columnList = "bookingId"),
        @Index(name = "idx_activity_occurrence_stock_log_request", columnList = "clientRequestId")
})
public class ActivityOccurrenceStockLog extends BaseEntity {

    @Column(nullable = false)
    private Long occurrenceId;

    @Column
    private Long bookingId;

    @Column
    private Long userId;

    @Column(nullable = false, length = 20)
    private String operationType;

    @Column(nullable = false)
    private Integer quantity;

    @Column(nullable = false)
    private Integer beforeBooked;

    @Column(nullable = false)
    private Integer afterBooked;

    @Column(nullable = false, length = 20)
    private String stockSource;

    @Column(length = 80)
    private String clientRequestId;

    @Column(length = 500)
    private String remark;
}
