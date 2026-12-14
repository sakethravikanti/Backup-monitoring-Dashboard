package com.saketh.backupsmonitor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

@SpringBootApplication
@EnableScheduling
public class BackupsDbApplication extends SpringBootServletInitializer{
	
	@Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
		return application.sources(BackupsDbApplication.class)
	            // This property does the same job as setRegisterErrorPageFilter(false)
	            // but avoids the compilation error in newer Spring versions.
	            .properties("server.error.whitelabel.enabled=false");
    }

	public static void main(String[] args) {
		SpringApplication.run(BackupsDbApplication.class, args);
	}

}
