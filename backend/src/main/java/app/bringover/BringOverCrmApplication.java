package app.bringover;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BringOverCrmApplication {

    public static void main(String[] args) {
        SpringApplication.run(BringOverCrmApplication.class, args);
    }
}
