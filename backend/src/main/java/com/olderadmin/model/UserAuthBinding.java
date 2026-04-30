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
@Table(name = "user_auth_binding",
        uniqueConstraints = @UniqueConstraint(name = "uk_auth_type_subject", columnNames = {"authType", "authSubject"}),
        indexes = {
                @Index(name = "idx_binding_user", columnList = "userId"),
                @Index(name = "idx_binding_user_type", columnList = "userId,authType")
        })
public class UserAuthBinding extends BaseEntity {

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String authType;

    @Column(nullable = false, length = 128)
    private String authSubject;

    @Column(length = 255)
    private String credentialHash;

    @Column(nullable = false)
    private Integer isPrimary = 0;

    @Column(nullable = false, length = 20)
    private String bindingStatus = "ACTIVE";

    @Column
    private LocalDateTime lastUsedAt;
}
