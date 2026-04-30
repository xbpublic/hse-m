package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "operation_log")
public class OperationLog extends BaseEntity {
    @Column(nullable = false, length = 40)
    private String operatorName;

    @Column(nullable = false, length = 40)
    private String module;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(nullable = false, length = 20)
    private String result;

    @Column(length = 200)
    private String ip;

    @Column(length = 1000)
    private String detail;
}
