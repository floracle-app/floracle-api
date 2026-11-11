package com.floracle.floracleapi.dto;

import com.floracle.floracleapi.model.Climate;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserResponseDto {
    private String id;
    private String firstName;
    private String lastName;
    private String email;
    private ClimateDto climate;
    private List<ZoneDto> zones;
    private String tempUnit;
    private String zipcode;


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


