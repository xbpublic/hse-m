package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "qr_code_ticket", indexes = {
        @Index(name = "idx_qr_code_ticket_booking", columnList = "bookingId,codeType,ticketStatus,expiresAt"),
        @Index(name = "idx_qr_code_ticket_occurrence", columnList = "occurrenceId,codeType,ticketStatus,expiresAt"),
        @Index(name = "idx_qr_code_ticket_user", columnList = "userId,codeType,ticketStatus,expiresAt"),
        @Index(name = "idx_qr_code_ticket_status", columnList = "ticketStatus,expiresAt")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_qr_code_ticket_no", columnNames = "ticketNo")
})
public class QrCodeTicket extends BaseEntity {

    @Column(nullable = false, unique = true, length = 64)
    private String ticketNo;

    @Column(nullable = false, length = 20)
    private String codeType;

    @Column(nullable = false, length = 20)
    private String ticketStatus;

    @Column(nullable = false)
    private Long userId;

    @Column
    private Long bookingId;

    @Column
    private Long occurrenceId;

    @Column(nullable = false, length = 32)
    private String sceneCode;

    @Column(nullable = false)
    private Integer payloadVersion = 1;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column
    private LocalDateTime invalidatedAt;

    @Column(length = 100)
    private String invalidatedReason;

    @Column
    private LocalDateTime consumedAt;

    @Column(nullable = false)
    private Integer consumeCount = 0;

    @Column(nullable = false)
    private Integer maxConsumeCount = 1;

    @Column(nullable = false, length = 32)
    private String createdBy = "USER_API";
}
