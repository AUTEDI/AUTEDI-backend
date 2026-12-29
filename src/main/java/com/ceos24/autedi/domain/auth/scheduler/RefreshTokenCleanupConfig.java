package com.ceos24.autedi.domain.auth.scheduler;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RefreshTokenCleanupProperties.class)
public class RefreshTokenCleanupConfig {}
