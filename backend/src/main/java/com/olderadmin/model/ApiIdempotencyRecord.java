package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "api_idempotency_record", indexes = {
        @Index(name = "idx_api_idempotency_operator", columnList = "operatorId,endpointKey"),
        @Index(name = "idx_api_idempotency_resource", columnList = "resourceType,resourceId")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_api_idempotency_request", columnNames = {"operatorId", "endpointKey", "requestKey"})
})
public class ApiIdempotencyRecord extends BaseEntity {

    @Column(nullable = false)
    private Long operatorId;

    @Column(nullable = false, length = 120)
    private String endpointKey;

    @Column(nullable = false, length = 80)
    private String requestKey;

    @Column(nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false, length = 40)
    private String resourceType;

    @Column
    private Long resourceId;

    @Column(nullable = false, length = 20)
    private String status = "PROCESSING";

    @Lob
    @Column(columnDefinition = "longtext")
    private String responseBody;
}
