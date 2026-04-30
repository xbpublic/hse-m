package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "qr_scan_log", indexes = {
        @Index(name = "idx_qr_scan_log_ticket", columnList = "ticketNo,scannedAt"),
        @Index(name = "idx_qr_scan_log_booking", columnList = "bookingId,scannedAt"),
        @Index(name = "idx_qr_scan_log_operator", columnList = "operatorId,scannedAt"),
        @Index(name = "idx_qr_scan_log_request", columnList = "requestId")
})
public class QrScanLog extends BaseEntity {

    @Column(length = 64)
    private String requestId;

    @Column(length = 64)
    private String ticketNo;

    @Column(length = 20)
    private String codeType;

    @Column(nullable = false, length = 32)
    private String sceneCode;

    @Column(nullable = false, length = 20)
    private String scanMode;

    @Column(nullable = false, length = 20)
    private String scanResult;

    @Column(length = 64)
    private String resultCode;

    @Column
    private Long bookingId;

    @Column
    private Long occurrenceId;

    @Column
    private Long userId;

    @Column(length = 64)
    private String deviceId;

    @Column(length = 100)
    private String deviceName;

    @Column(length = 64)
    private String gateCode;

    @Column
    private Long operatorId;

    @Column(length = 64)
    private String operatorName;

    @Column(length = 300)
    private String denyReason;

    @Column(nullable = false)
    private LocalDateTime scannedAt;
}
