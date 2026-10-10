package com.floracle.floracleapi.model;

import jakarta.persistence.*;

@Entity
@Table(name = "zip_codes")
public class ZipCode {

    @Id
    @Column(name = "zip_code", length = 10, nullable = false)
    private String zipCode;

    @Column(length = 100)
    private String city;

    @Column(name = "state_code", length = 10)
    private String stateCode;

    @Column(nullable = false, precision = 9, scale = 6)
    private Double latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private Double longitude;

    public ZipCode() {}

    public String getZipCode() { return zipCode; }
    public void setZipCode(String zipCode) { this.zipCode = zipCode; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getStateCode() { return stateCode; }
    public void setStateCode(String stateCode) { this.stateCode = stateCode; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
}
