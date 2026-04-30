package com.olderadmin.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.file")
public class FileAccessProperties {

    private String publicBaseUrl = "";
    private String publicMode = "mixed";
}
