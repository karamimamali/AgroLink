package com.agrolink.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "farmer_profiles")
public class FarmerProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", unique = true)
    private UserAccount user;

    @Column(nullable = false)
    private String voen;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String surname;

    @Column(nullable = false)
    private String phoneNumber;

    @Column(nullable = false)
    private String farmLocation;

    @Column(nullable = false, length = 2000)
    private String soilInformation;

    @Column(length = 2000)
    private String certificates;

    @Column(nullable = false)
    private Double rating = 4.6;
}
