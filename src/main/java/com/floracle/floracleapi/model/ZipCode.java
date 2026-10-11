package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "zip_code")
public class ZipCode {

    @Id
    @Column(length = 10, nullable = false)
    private String zipCode;
    @Column(nullable = false)
    private double latitude;
    @Column(nullable = false)
    private double longitude;

}
