package com.agrolink.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "farmer_id")
    private FarmerProfile farmer;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductAvailability availability;

    @Column(nullable = false)
    private Double quantity;

    @Column(nullable = false)
    private Double minimumOrderAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 2000)
    private String description;

    private String photoUrl;

    private LocalDate expectedHarvestDate;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
