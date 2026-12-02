package lab.upload.storage;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

    @Bean
    public FileStorage fileStorage(StorageProperties props) throws IOException {
        if (props.getMode() == StorageProperties.Mode.NAIVE) {
            return new NaiveFileStorage(props);
        }
        return new SecureFileStorage(props);
    }
}
