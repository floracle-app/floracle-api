package com.floracle.floracleapi.dto;

import com.floracle.floracleapi.model.Climate;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class UserResponseDto {
    private String id;
    private String firstName;
    private String lastName;
    private String email;
    private ClimateDto climate;
    private List<ZoneDto> zones;
    private String tempUnit;


    private String lightUnit;
    private String potSizeUnit;


}

//export type User = {
//id: string;
//firstName: string;
//lastName: string;
//email: string;
//climate: Climate;
//zones: Zone[];
//tempUnit: "C" | "F";
//volumeUnit: "L" | "gal";
//        };


//public class UserResponseDto {
//    private String id;
//    private String firstName;
//    private String lastName;
//    private String email;
//    private String username;
//    private String password;
//    private String zipcode;
//    private String theme;
//    private Boolean notificationsEnabled;
//    private Integer dataRetentionDays;
//    private String tempUnit;
//    private String lightUnit;
//    private String potSizeUnit;
//    private ClimateDto climate;
//    private List<ZoneDto> zones;
//}


