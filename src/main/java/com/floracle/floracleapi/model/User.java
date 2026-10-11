package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "`user`")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String firstName;
    private String lastName;
    @Column(unique = true)
    private String email;
    private String theme;
    private Boolean notificationsEnabled;
    private Integer dataRetentionDays;
    private String tempUnit;
    private String lightUnit;
    private String volumeUnit;
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    private UUID sessionId;
    private String zipcode;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "climate_id", foreignKey = @ForeignKey(name = "fk_users_climate"))
    private Climate climate;

}
