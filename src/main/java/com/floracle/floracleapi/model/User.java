package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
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
    @Column(unique = true)
    private String username;
    private String password;
    private String zipcode;
    @Builder.Default
    @ColumnDefault("'Dark'")
    private String theme = "Dark";
    @Builder.Default
    @ColumnDefault("true")
    private Boolean notificationsEnabled =true;
    @Builder.Default
    @ColumnDefault("'only_problems'")
    private String nudgeTime = "only_problems";
    private String expoPushToken;
    @Builder.Default
    @ColumnDefault("180")
    private Integer dataRetentionDays = 180;
    @Builder.Default
    @ColumnDefault("'F'")
    private String tempUnit = "F";
    @Builder.Default
    @ColumnDefault("'lux'")
    private String lightUnit = "lux";
    @Builder.Default
    @ColumnDefault("'in'")
    private String potSizeUnit = "in";
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    private UUID sessionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "climate_id", foreignKey = @ForeignKey(name = "fk_users_climate"))
    private Climate climate;

}
