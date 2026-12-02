package lab.upload;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class UploadLabApplication {

    public static void main(String[] args) {
        SpringApplication.run(UploadLabApplication.class, args);
    }
}
