package com.floracle.floracleapi.alert;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on @Scheduled for the alert check - kept here so no shared class has to change */
@Configuration
@EnableScheduling
public class AlertSchedulingConfig {
}
