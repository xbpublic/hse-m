package com.olderadmin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "banner")
public class Banner extends BaseEntity {
    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 500)
    private String imageUrl;

    @Column(length = 500)
    private String linkUrl;

    @Column(length = 60)
    private String targetType;

    @Column(nullable = false)
    private Integer sortNo = 1;

    @Column(nullable = false)
    private Integer status = 1;

    @Column(length = 300)
    private String description;
}
