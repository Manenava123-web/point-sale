package mx.com.sale;

import mx.com.sale.config.LocalInstall;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

@SpringBootApplication(exclude = { SecurityAutoConfiguration.class })
@ComponentScan(basePackages = { "mx.com.sale" })
public class RunApplication {

    public static void main(String[] args) {
        if (!LocalInstall.prepare(args)) {
            return;
        }
        SpringApplication.run(RunApplication.class, args);
    }

}
